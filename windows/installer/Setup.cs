using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Threading;
using System.Windows.Forms;

[assembly:AssemblyProduct("MahaKey")]
[assembly:AssemblyCompany("MAHAMIR")]
[assembly:AssemblyDescription("MahaKey offline installer for Windows x64")]
[assembly:AssemblyVersion("0.1.3.0")]
[assembly:AssemblyFileVersion("0.1.3.0")]

internal sealed class Package {
 internal readonly string root, desktop, startup;
 internal string App { get {return Path.Combine(root,"MahaKey.exe");} }
 internal string Link {get{return Path.Combine(desktop,"MahaKey.lnk");}}
 internal Package(string programs,string desktopFolder,string startupFolder){
  startup=Path.Combine(startupFolder,"MahaKey.lnk");
  root=Path.Combine(programs,"MahaKey","0.1.3");desktop=desktopFolder;
 }
 static void CheckDirectory(string d){
  for(var t=new DirectoryInfo(d);t!=null;t=t.Parent)
   if(t.Exists && (t.Attributes&FileAttributes.ReparsePoint)!=0)throw new IOException("مسیر نصب به پوشهٔ دیگری پیوند دارد.");
 }
 static string Hash(Stream data){
  using(var sha=SHA256.Create())return BitConverter.ToString(sha.ComputeHash(data)).Replace("-","").ToLowerInvariant();
 }
 static void Validate(string dir,bool complete) {
  CheckDirectory(dir);CheckDirectory(Path.Combine(dir,"models"));
  foreach(var kv in Contents.Files){
   string p=Path.Combine(dir,kv.Key);
   if(!File.Exists(p)&&!complete)continue;
   if((File.GetAttributes(p)&FileAttributes.ReparsePoint)!=0)throw new IOException("پیوند فایل قابل قبول نیست.");
   using(var f=File.OpenRead(p))if(Hash(f)!=kv.Value)throw new InvalidDataException("فایل تأیید نشد • "+kv.Key);
  }
 }
 static void CleanOwned(string dir){
  CheckDirectory(dir);CheckDirectory(Path.Combine(dir,"models"));
  foreach(string name in Contents.Files.Keys){
   var p=Path.Combine(dir,name);if(File.Exists(p))File.Delete(p);
  }
  foreach(var d in new[]{Path.Combine(dir,"models"),dir})
   if(Directory.Exists(d)&&!Directory.EnumerateFileSystemEntries(d).Any())Directory.Delete(d,false);
 }
 internal void Extract(Stream payload){
  if(Hash(payload)!=Contents.Archive)throw new InvalidDataException("فایل نصب ناقص یا تغییر یافته است.");
  payload.Position=0;
  string parent=Path.GetDirectoryName(root);
  CheckDirectory(parent);
  if(Directory.Exists(root)){Validate(root,true);return;}
  string staging=Path.Combine(parent,"setup-"+Guid.NewGuid().ToString("N"));
  Directory.CreateDirectory(Path.Combine(staging,"models"));
  try{
   using(var zip=new ZipArchive(payload,ZipArchiveMode.Read,true)){
    if(zip.Entries.Count!=Contents.Files.Count)throw new InvalidDataException();
    foreach(var item in zip.Entries){
     if(!Contents.Files.ContainsKey(item.FullName))throw new InvalidDataException();
     using(var src=item.Open())
     using(var file=new FileStream(Path.Combine(staging,item.FullName),FileMode.CreateNew,FileAccess.Write,FileShare.None))
       src.CopyTo(file);
    }
   }
   Validate(staging,true);
   Directory.Move(staging,root);
  }finally{if(Directory.Exists(staging))CleanOwned(staging);}
 }
 internal void Install(){
  using(var s=Assembly.GetExecutingAssembly().GetManifestResourceStream("MahaKey.payload"))Extract(s);
 }
 internal bool Shortcut(bool create){
  if(!Directory.Exists(desktop))return false;
  if(!create&&!File.Exists(Link))return true;
  if(File.Exists(Link)){
    if((File.GetAttributes(Link)&FileAttributes.ReparsePoint)!=0||!ShellLink.Matches(Link,App))return false;
    if(!create)File.Delete(Link);
    return true;
  }
  return create && ShellLink.Create(Link,App);
 }
 internal void Remove(){
  Validate(root,false);
  foreach(string p in new[]{App,Path.Combine(root,"tinyasr.dll")}){
   if(File.Exists(p))using(var f=File.Open(p,FileMode.Open,FileAccess.Read,FileShare.None)){}
  }
  ShellLink.Startup(startup,App,false);Shortcut(false);CleanOwned(root);
 }
 internal void Launch(){
  Validate(root,true);
  Process.Start(new ProcessStartInfo(App){WorkingDirectory=root,UseShellExecute=false});
 }
}

class Setup:Form {
 [DllImport("kernel32.dll")]static extern bool SetDefaultDllDirectories(uint flags);
 [DllImport("user32.dll")]static extern bool SetProcessDPIAware();
 Package pkg;Label info,title;Button main,other,locale;CheckBox autoStart;
 bool installed,done,fa,linked,autoOk;
 static readonly Color ink=Color.FromArgb(7,26,43),aqua=Color.FromArgb(34,229,232);
 string T(string en,string f){return fa?f:en;}
 Label TextLine(string label,int y,int h,float size,Color color){
  var a=new Label{Text=label,Bounds=new Rectangle(24,y,456,h),ForeColor=color,Font=new Font("Tahoma",size,FontStyle.Regular,GraphicsUnit.Pixel),TextAlign=ContentAlignment.MiddleLeft};Controls.Add(a);return a;
 }
 Button ActionButton(int x,int w,bool primary){
  var b=new Button{Bounds=new Rectangle(x,277,w,44),ForeColor=primary?ink:Color.White,BackColor=primary?aqua:Color.FromArgb(20,53,73),FlatStyle=FlatStyle.Flat,Font=new Font("Tahoma",15,FontStyle.Bold,GraphicsUnit.Pixel)};
  b.FlatAppearance.BorderSize=0;Controls.Add(b);return b;
 }
 void RefreshLabels(){
  locale.Text=fa?"English":"فارسی";
  title.RightToLeft=info.RightToLeft=autoStart.RightToLeft=fa?RightToLeft.Yes:RightToLeft.No;
  title.Text=done?T("MahaKey is installed","مهاکی نصب شد"):installed?T("Manage MahaKey","مدیریت مهاکی"):T("Install MahaKey","نصب مهاکی");
  info.Text=done?(linked&&autoOk?T("Open MahaKey. The two shortcuts shown at the bottom work even when the widget is hidden in the system tray.","مهاکی را باز کن. دو میانبر پایین پنجره حتی وقتی ویجت کنار ساعت پنهان است کار می‌کنند."):T("Check the shortcuts. You can open MahaKey from the folder below.","میانبرها را بررسی کن. می‌توانی برنامه را از پوشهٔ زیر باز کنی.")):installed?T("This version is installed. Close MahaKey before uninstalling.","این نسخه نصب شده است. پیش از حذف، مهاکی را ببند."):T("Offline English and Persian dictation. Both speech models are included. A desktop shortcut opens the widget.","تبدیل آفلاین گفتار فارسی و انگلیسی به متن. هر دو مدل همراه برنامه هستند و میانبر روی دسکتاپ ساخته می‌شود.");
  autoStart.Text=T("Start with Windows in the system tray","اجرا کنار ساعت هنگام ورود به ویندوز");
  autoStart.Visible=!installed&&!done;
  main.Text=installed||done?T("Open MahaKey","اجرای مهاکی"):T("Install","نصب");
  other.Text=installed?T("Uninstall","حذف برنامه"):done?T("Close","بستن"):T("Cancel","انصراف");
 }
 internal Setup(Package package){
  pkg=package;installed=File.Exists(pkg.App);
  Text="MahaKey  •  0.1.3";Icon=Icon.ExtractAssociatedIcon(Application.ExecutablePath);
  ClientSize=new Size(504,347);StartPosition=FormStartPosition.CenterScreen;MaximizeBox=false;FormBorderStyle=FormBorderStyle.FixedDialog;BackColor=ink;
  TextLine("MahaKey    /    Windows x64    /    0.1.3",16,38,18,aqua);
  locale=ActionButton(386,94,false);locale.Bounds=new Rectangle(386,17,94,35);locale.BringToFront();
  locale.Click+=delegate{fa=!fa;RefreshLabels();};
  title=TextLine("",61,38,24,Color.White);
  info=TextLine("",101,68,15,Color.White);
  autoStart=new CheckBox{Checked=true,ForeColor=Color.White,Bounds=new Rectangle(24,172,456,30),Font=new Font("Tahoma",15,FontStyle.Regular,GraphicsUnit.Pixel)};Controls.Add(autoStart);
  var path=TextLine(pkg.root,211,54,13,Color.LightSteelBlue);path.AutoEllipsis=true;
  main=ActionButton(274,206,true);other=ActionButton(24,155,false);
  AcceptButton=main;CancelButton=other;RefreshLabels();
  main.Click+=delegate{
   try{
    if(installed||done){pkg.Launch();Close();return;}
    main.Enabled=other.Enabled=false;info.Text=T("Checking files and installing…","در حال بررسی فایل‌ها و نصب…");Refresh();pkg.Install();done=true;
    try{linked=pkg.Shortcut(true);}catch{linked=false;}
    try{autoOk=ShellLink.Startup(pkg.startup,pkg.App,autoStart.Checked);}catch{autoOk=false;}
    RefreshLabels();
   }catch(Exception){MessageBox.Show(this,T("Installation or launch failed. Check the package and folder permissions.","نصب یا اجرا ناموفق بود. فایل نصب و مجوز پوشه را بررسی کن."),"MahaKey",MessageBoxButtons.OK,MessageBoxIcon.Error);}
   finally{main.Enabled=other.Enabled=true;}
  };
  other.Click+=delegate{
   if(!installed){Close();return;}
   if(MessageBox.Show(this,T("Remove this version and its shortcuts?","فایل‌های این نسخه و میانبرهای آن حذف شوند؟"),"MahaKey",MessageBoxButtons.YesNo,MessageBoxIcon.Question,MessageBoxDefaultButton.Button2)!=DialogResult.Yes)return;
   try{pkg.Remove();MessageBox.Show(this,T("MahaKey was removed.","مهاکی حذف شد."));Close();}catch(Exception){MessageBox.Show(this,T("Could not remove MahaKey. Close it and try again.","حذف کامل نشد. برنامه را ببند و دوباره تلاش کن."));}
  };
 }
 [STAThread]static int Main(string[] args){
  if(!SetDefaultDllDirectories(0x800))return 2;
  SetProcessDPIAware();Application.EnableVisualStyles();
  bool unique;using(var guard=new Mutex(true,@"Local\MahaKey.OfflineSetup.013",out unique)){
   if(!unique)return 3;
   var p=new Package(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Programs"),Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),Environment.GetFolderPath(Environment.SpecialFolder.Startup));
   Application.Run(new Setup(p));return 0;
  }
 }
}
