using System;
using System.IO;
using System.Threading;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;
using System.Collections.Generic;
using System.Web.Script.Serialization;
using System.Security.Cryptography;
using Ptr = System.IntPtr;

sealed class Speech : IDisposable {
 const string D="tinyasr.dll";
 [DllImport(D)] static extern Ptr tinyasr_load_file(byte[] model,byte[] vad,byte[] err,UIntPtr len);
 [DllImport(D)] static extern int tinyasr_set_para_file(Ptr m,byte[] para,byte[] err,UIntPtr len);
 [DllImport(D)] static extern void tinyasr_set_threads(Ptr m,uint n);
 [DllImport(D)] static extern Ptr tinyasr_session_new(Ptr m,string language,Ptr clock,uint beam,int low,byte[] err,UIntPtr len);
 [DllImport(D)] static extern Ptr tinyasr_session_lang(Ptr s);
 [DllImport(D)] static extern Ptr tinyasr_session_push(Ptr s,float[] data,UIntPtr n);
 [DllImport(D)] static extern Ptr tinyasr_session_finish(Ptr s);
 [DllImport(D)] static extern void tinyasr_session_free(Ptr s);
 [DllImport(D)] static extern void tinyasr_free(Ptr m);
 Ptr model, session;
 string lang,committed="";
 JavaScriptSerializer parser=new JavaScriptSerializer{MaxJsonLength=8388608};
 static string Utf(Ptr p){
   if(p==Ptr.Zero)return "";
   int n=0;while(Marshal.ReadByte(p,n)!=0)n++;
   byte[] b=new byte[n];Marshal.Copy(p,b,0,n);return Encoding.UTF8.GetString(b);
 }
 static byte[] Asset(string name,string expected){
   var path=Path.Combine(AppDomain.CurrentDomain.BaseDirectory,"models",name);
   using(var h=SHA256.Create())using(var f=File.OpenRead(path))
     if(BitConverter.ToString(h.ComputeHash(f)).Replace("-","").ToLowerInvariant()!=expected)
       throw new InvalidDataException("مدل آسیب دیده است • "+name);
   return Encoding.UTF8.GetBytes(path+"\0");
 }
 public Speech(string mode){
  lang=mode=="en"?"en":"fa";
  var asr=mode=="fa-only"?Asset("fa.tzf","a80a02ad9ebf8d07b44ab748f7117a76406dab060b4db24d919095e4aab18d8e"):Asset("en-fa.tzf","35464d05b0f542c898a1194fb7d5abcb99f2743760abcf4dc48934e08a0583c8");
  var vad=Asset("silero_vad.onnx","f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31");
  var para=Asset("tinypar.tpar","0a1d94dd4580a67ba3a38946ff66681e2640bf02e411604410a12b6103896ac9");
  byte[] err=new byte[1024];var len=(UIntPtr)1024;
  try{
   model=tinyasr_load_file(asr,vad,err,len);
   if(model==Ptr.Zero)throw new InvalidDataException("بارگذاری مدل ناموفق بود");
   tinyasr_set_threads(model,2);
   if(tinyasr_set_para_file(model,para,err,len)==0)throw new InvalidDataException("خطای مدل بندبندی");
   session=tinyasr_session_new(model,lang,Ptr.Zero,4,0,err,len);
   if(session==Ptr.Zero||Utf(tinyasr_session_lang(session))!=lang)throw new InvalidDataException("خطای زبان مدل");
  }catch{Dispose();throw;}
 }
 public void Dispose(){
   if(session!=Ptr.Zero){tinyasr_session_free(session);session=Ptr.Zero;}
   if(model!=Ptr.Zero){tinyasr_free(model);model=Ptr.Zero;}
 }
 static string Words(object list,string start){
   var b=new StringBuilder(start);
   foreach(Dictionary<string,object> w in (object[])list){
    string v=(string)w["text"];
    if(v.Length==0)continue;
    if(b.Length>0&&!Char.IsWhiteSpace(b[b.Length-1])&&!Char.IsWhiteSpace(v[0])&&!(w.ContainsKey("join")&&(bool)w["join"])) b.Append(' ');
    b.Append(v);
   }return b.ToString();
 }
 public static string Normalize(string s){
   s=Regex.Replace(s.Replace('ي','ی').Replace('ى','ی').Replace('ك','ک').Replace('ة','ه'),"[\u0640\u064B-\u0652]","");
   return Regex.Replace(Regex.Replace(Regex.Replace(s,@"[ \t]*‌[ \t]*","‌"),@"[ \t]+"," "),@" +([،؛؟!.,:;])","$1").Trim();
 }
 string Read(Ptr p,bool final){
   string json=Utf(p),preview=committed;
   if(json.Length>0)foreach(Dictionary<string,object> e in parser.DeserializeObject(json) as object[]){
     switch((string)e["type"]){
      case "commit":preview=committed=Words(e["words"],committed);break;
      case "replace":preview=committed=Words(e["words"],"");break;
      case "partial":preview=Words(e["tail"],Words(e["open"],committed));break;
     }
   }
   if(!final&&(json==""||json=="[]"))return null;
   var result=final?committed:preview;
   return lang=="fa"?Normalize(result):result.Trim();
 }
 public string Push(float[] pcm){return Read(tinyasr_session_push(session,pcm,(UIntPtr)pcm.Length),false);}
 public string Finish(){return Read(tinyasr_session_finish(session),true);}
}

sealed class Mic:IDisposable {
 [StructLayout(LayoutKind.Sequential,Pack=2)]
 struct Format {public ushort type,channels;public uint hz,rate;public ushort align,bits,extra;}
 [StructLayout(LayoutKind.Sequential)]
 struct Header {public Ptr data; public uint size,recorded;public Ptr user;public uint flags,loops;public Ptr next,reserved;}
 [DllImport("winmm.dll")] static extern uint waveInOpen(out Ptr h,uint device,ref Format fmt,Ptr cb,Ptr instance,uint flags);
 [DllImport("winmm.dll")] static extern uint waveInPrepareHeader(Ptr h,Ptr p,int size);
 [DllImport("winmm.dll")] static extern uint waveInUnprepareHeader(Ptr h,Ptr p,int size);
 [DllImport("winmm.dll")] static extern uint waveInAddBuffer(Ptr h,Ptr p,int size);
 [DllImport("winmm.dll")] static extern uint waveInStart(Ptr h);
 [DllImport("winmm.dll")] static extern uint waveInReset(Ptr h);
 [DllImport("winmm.dll")] static extern uint waveInClose(Ptr h);
 [DllImport("winmm.dll")] public static extern uint waveInGetNumDevs();
 Ptr handle;List<Ptr> headers=new List<Ptr>();int index;
 int size=Marshal.SizeOf(typeof(Header));
 static void Check(uint rc){if(rc!=0)throw new IOException("میکروفون در دسترس نیست • "+rc);}
 public static uint Probe(){var f=new Format{type=1,channels=1,hz=16000,rate=32000,align=2,bits=16};Ptr h;return waveInOpen(out h,UInt32.MaxValue,ref f,Ptr.Zero,Ptr.Zero,1);}
 public Mic(){
   var f=new Format{type=1,channels=1,hz=16000,rate=32000,align=2,bits=16};
   Check(waveInOpen(out handle,UInt32.MaxValue,ref f,Ptr.Zero,Ptr.Zero,0));
   try{
    for(int i=0;i<32;i++){
      var p=Marshal.AllocHGlobal(size);
      Marshal.StructureToPtr(new Header{data=Marshal.AllocHGlobal(2048),size=2048},p,false);
      headers.Add(p);Check(waveInPrepareHeader(handle,p,size));Check(waveInAddBuffer(handle,p,size));
    }
    Check(waveInStart(handle));
   }catch{Dispose();throw;}
 }
 public float[] Next(bool drain){
   var p=headers[index]; var h=(Header)Marshal.PtrToStructure(p,typeof(Header));
   if((h.flags&1)==0||h.recorded==0)return null;
   var raw=new short[h.recorded/2];Marshal.Copy(h.data,raw,0,raw.Length);
   if(!drain)Check(waveInAddBuffer(handle,p,size));
   index=(index+1)%headers.Count;
   var pcm=new float[raw.Length];for(int i=0;i<raw.Length;i++)pcm[i]=raw[i]/32768f;return pcm;
 }
 public void Stop(){Check(waveInReset(handle));}
 public void Dispose(){
   if(handle==Ptr.Zero)return; waveInReset(handle);
   foreach(Ptr p in headers){
    if(waveInUnprepareHeader(handle,p,size)==0){Marshal.FreeHGlobal(Marshal.ReadIntPtr(p));Marshal.FreeHGlobal(p);}
   }
   waveInClose(handle);handle=Ptr.Zero;
 }
}
