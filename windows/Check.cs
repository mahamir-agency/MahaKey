using System;
using System.IO;
using System.Threading;
using System.Text;
class Check {
 static int Main(string[] args){
  Console.OutputEncoding=new UTF8Encoding(false);int rc=1;
  var t=new Thread(new ThreadStart(delegate{
   try{
    Console.WriteLine("Input devices visible: "+Mic.waveInGetNumDevs());
    Console.WriteLine("Input 16 kHz PCM query (0 = supported): "+Mic.Probe());
    if(Speech.Normalize("  كليد  2.1  ،  مي ‌ شود ")!="کلید 2.1، می‌شود")throw new Exception("normalization");
    foreach(var mode in new[]{"fa","fa-only","en"})using(var engine=new Speech(mode)){
      for(int i=0;i<18;i++)engine.Push(new float[1024]);
      if(engine.Finish().Trim().Length!=0)throw new Exception("silence");
      Console.WriteLine("PASS load, language and silence "+mode);
    }
    if(args.Length==2){
      var bytes=File.ReadAllBytes(args[1]);int pos=12;
      if(BitConverter.ToUInt16(bytes,20)!=1||BitConverter.ToUInt16(bytes,22)!=1||BitConverter.ToInt32(bytes,24)!=16000||BitConverter.ToInt16(bytes,34)!=16)throw new Exception("Use mono PCM16 WAV 16 kHz");
      while(Encoding.ASCII.GetString(bytes,pos,4)!="data"){int n=BitConverter.ToInt32(bytes,pos+4);pos+=8+n+n%2;}
      int end=pos+8+BitConverter.ToInt32(bytes,pos+4);pos+=8;
      using(var engine=new Speech(args[0])){
       int updates=0;
       while(pos<end){
        var data=new float[Math.Min(1024,(end-pos)/2)];if(data.Length==0)break;
        for(int i=0;i<data.Length;i++,pos+=2)data[i]=BitConverter.ToInt16(bytes,pos)/32768f;
        var result=engine.Push(data);if(!String.IsNullOrEmpty(result))updates++;
       }
       string text=engine.Finish();Console.WriteLine("Updates: "+updates);Console.WriteLine(text);
       if(text.Length==0)throw new Exception("no output");
      }
    }
    rc=0;
   }catch(Exception e){Console.WriteLine(e);}
  }),16*1024*1024);t.Start();t.Join();return rc;
 }
}
