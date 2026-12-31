using System;
using System.IO;
using System.Threading;
using System.Diagnostics;
using System.Windows.Forms;
sealed class Mic: IDisposable {
 byte[] wave=File.ReadAllBytes(Environment.GetEnvironmentVariable("SAMPLE"));int pos=12,end;
 public Mic(){while(System.Text.Encoding.ASCII.GetString(wave,pos,4)!="data"){int n=BitConverter.ToInt32(wave,pos+4);pos+=8+n+n%2;}
 end=pos+8+BitConverter.ToInt32(wave,pos+4);pos+=8;Exhausted=false;}
 public static volatile bool Exhausted;
 public float[] Next(bool draining){
 if(pos>=end){Exhausted=true;return null;}var f=new float[Math.Min(1024,(end-pos)/2)];for(int i=0;i<f.Length;i++,pos+=2)f[i]=BitConverter.ToInt16(wave,pos)/32768f;
 return f;}
 public void Stop(){} public void Dispose(){}
}
class TestWidget:Widget {
 public TestWidget():base(true){}
 public void Hotkey(int id){var m=Message.Create(Handle,0x312,new IntPtr(id),IntPtr.Zero);base.WndProc(ref m);}
}
class Integration {
 static void Wait(Func<bool> condition){
  var sw=Stopwatch.StartNew();while(!condition()){
   if(sw.Elapsed.TotalSeconds>70)throw new Exception("timed out");
   Application.DoEvents();Thread.Sleep(20);
  }
 }
 [STAThread] static int Main(){
  try{
   Application.EnableVisualStyles();
   using(var widget=new TestWidget()){
    widget.Left=-8200;widget.Top=-8800;widget.Show();Application.DoEvents();
    Button record=null,clear=null;TextBox box=null;
    foreach(Control c in widget.Controls){
     if(c.Name=="Record")record=(Button)c;
     if(c.Name=="Clear")clear=(Button)c;
     if(c is TextBox)box=(TextBox)c;
    }
    if(record.Text!="Record"||!widget.Controls["Speech"].Text.Contains("English"))throw new Exception("default");
    ((Button)widget.Controls["Interface"]).PerformClick();
    if(record.Text!="ضبط"||!widget.Controls["Speech"].Text.Contains("انگلیسی"))throw new Exception("UI changed speech");
    var flags=System.Reflection.BindingFlags.Instance|System.Reflection.BindingFlags.NonPublic;
    typeof(Widget).GetField("language",flags).SetValue(widget,"fa");
    ((Button)widget.Controls["Interface"]).PerformClick();
    if(record.Text!="Record"||!widget.Controls["Speech"].Text.Contains("Persian")||box.RightToLeft!=RightToLeft.Yes)throw new Exception("speech override");
    Console.WriteLine("PASS EN default, FA interface and independent speech choice");
    ((Button)widget.Controls["Hide"]).PerformClick();if(widget.Visible||widget.IsDisposed)throw new Exception("X must hide");widget.Hotkey(2);if(!widget.Visible||box.ReadOnly)throw new Exception("Show must not record");widget.Hide();widget.Hotkey(1);if(!widget.Visible||!box.ReadOnly)throw new Exception("Record key");Wait(()=>Mic.Exhausted||!box.ReadOnly);
    if(!Mic.Exhausted)throw new Exception("No capture");
    widget.Hotkey(1);Wait(()=>!box.ReadOnly);
    if(!box.Text.Contains("خورشید"))throw new Exception("No text");
    Console.WriteLine("PASS show from hidden, start/stop hotkey dispatch, Persian recognition, display");
    var saved=box.Text;record.PerformClick();clear.PerformClick();Wait(()=>!box.ReadOnly);
    if(saved!=box.Text)throw new Exception("cancel lost prior text");
    clear.PerformClick();if(box.Text.Length!=0)throw new Exception("clear failed");
    Console.WriteLine("PASS cancel, preserve, clear");widget.Close();
   }return 0;
  }catch(Exception e){Console.WriteLine(e);return 1;}
 }
}
