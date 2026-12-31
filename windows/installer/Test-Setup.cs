// Standalone test driver. The actual installer is loaded unchanged.
using System;
using System.IO;
using System.Reflection;
using System.Diagnostics;
using System.Windows.Forms;
using System.Drawing;
using System.Runtime.InteropServices;
class TestSetup {
 [DllImport("kernel32.dll")]static extern bool SetDefaultDllDirectories(uint flags);
 [DllImport("user32.dll")]static extern bool SetProcessDPIAware();
 const BindingFlags Flags=BindingFlags.Instance|BindingFlags.NonPublic|BindingFlags.Public;
 static object Call(object instance,string method,params object[] args){
  return instance.GetType().GetMethod(method,Flags).Invoke(instance,args);
 }
 static void Assert(bool ok,string label){
  if(!ok)throw new Exception(label);Console.WriteLine("PASS "+label);
 }
 static void Negative(Action a,string label){
  try{a();}catch(TargetInvocationException e){if(e.InnerException is InvalidDataException){Assert(true,label);return;}throw;}
  throw new Exception("Did not reject "+label);
 }
 [STAThread]static int Main(string[] args){
  try{
   SetDefaultDllDirectories(0x800);SetProcessDPIAware();Application.EnableVisualStyles();
   var a=Assembly.LoadFile(Path.GetFullPath(args[0]));
   var root=Path.GetFullPath(args[1]);var desk=Path.Combine(root,"desktop");
   var app=Path.Combine(root,"MahaKey","0.1.3");
   if(Directory.Exists(app))throw new Exception("test dir not fresh");
   Directory.CreateDirectory(desk);
   var startup=Path.Combine(root,"startup");Directory.CreateDirectory(startup);
   var package=Activator.CreateInstance(a.GetType("Package"),Flags,null,new object[]{root,desk,startup},null);
   using(var form=(Form)Activator.CreateInstance(a.GetType("Setup"),Flags,null,new[]{package},null)){
    form.StartPosition=FormStartPosition.Manual;form.Location=new Point(-8000,-8000);form.Show();Application.DoEvents();
    using(var b=new Bitmap(form.Width,form.Height)){form.DrawToBitmap(b,new Rectangle(0,0,b.Width,b.Height));b.Save(Path.Combine(root,"setup.png"),System.Drawing.Imaging.ImageFormat.Png);}
    form.Close();
   }
   Negative(()=>Call(package,"Extract",new MemoryStream(new byte[]{12,33,75})),"bad archive");
   Call(package,"Install");Call(package,"Install");
   Assert(Directory.GetFiles(app,"*",SearchOption.AllDirectories).Length==11,"11 embedded files / second install");
   Assert((bool)Call(package,"Shortcut",true)&&File.Exists(Path.Combine(desk,"MahaKey.lnk")),"desktop shortcut");
   var exe=Path.Combine(app,"MahaKey.exe");
   string autoLink=Path.Combine(startup,"MahaKey.lnk");
   var start=a.GetType("ShellLink").GetMethod("Startup",BindingFlags.Static|BindingFlags.NonPublic);
   foreach(bool enable in new[]{true,false,true}){
    Assert((bool)start.Invoke(null,new object[]{autoLink,exe,enable})&&File.Exists(autoLink)==enable,"startup option "+enable);
   }
   using(var p=Process.Start(new ProcessStartInfo(exe,"--preview \""+Path.Combine(root,"widget.png")+"\""){WorkingDirectory=app,UseShellExecute=false})){
    Assert(p.WaitForExit(12000)&&p.ExitCode==0&&File.Exists(Path.Combine(root,"widget.png")),"widget offline render");
   }
   var library=Path.Combine(app,"tinyasr.dll");
   var extra=Path.Combine(app,"unrelated.txt");File.WriteAllText(extra,"preserve");
   var original=File.ReadAllBytes(library);File.WriteAllText(library,"invalid");
   Negative(()=>Call(package,"Install"),"modified DLL");
   File.WriteAllBytes(library,original);
   File.Copy(args[2],Path.Combine(app,"Check.exe"));
   using(var p=Process.Start(new ProcessStartInfo(Path.Combine(app,"Check.exe"),"fa \""+args[3]+"\""){CreateNoWindow=true,UseShellExecute=false,RedirectStandardOutput=true,StandardOutputEncoding=System.Text.Encoding.UTF8,WorkingDirectory=app})){
    var line=p.StandardOutput.ReadToEnd();Assert(p.WaitForExit(30000)&&p.ExitCode==0&&line.Contains("خورشید"),"Persian ASR, all modes and silence");
   }
   Call(package,"Remove");
   Assert(!File.Exists(autoLink)&&!File.Exists(exe)&&!File.Exists(library)&&!File.Exists(Path.Combine(desk,"MahaKey.lnk"))&&File.Exists(extra),"uninstall preserves unrelated file");
   return 0;
  }catch(Exception e){Console.WriteLine(e.ToString());return 1;}
 }
}
