using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Windows.Forms;
using System.Windows.Automation;
using System.Runtime.InteropServices;
using System.IO;
using System.Threading;
using System.Collections.Concurrent;
using System.Diagnostics;
using Ptr=System.IntPtr;

class Widget:Form {
 [DllImport("user32.dll", EntryPoint="SendMessageW")]static extern Ptr ScrollText(Ptr h,int m,Ptr w,Ptr l);
 [DllImport("user32.dll")]static extern bool RegisterHotKey(Ptr h,int i,uint mods,uint key);
 [DllImport("user32.dll")]static extern bool UnregisterHotKey(Ptr h,int i);
 [DllImport("user32.dll")]static extern Ptr GetForegroundWindow();
 [DllImport("user32.dll")]static extern uint SendInput(uint n,Input[] data,int size);
 [StructLayout(LayoutKind.Explicit,Size=40)] struct Input{
   [FieldOffset(0)]public uint type; [FieldOffset(10)]public ushort ch; [FieldOffset(12)]public uint flags;
 }
 static readonly Color Ink=Color.FromArgb(7,26,43),Aqua=Color.FromArgb(34,229,232),PanelBg=Color.FromArgb(16,45,65),Muted=Color.FromArgb(169,201,220);
 readonly string prefs=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"MahaKey","window.txt");
 readonly Font small=new Font("Segoe UI",9,FontStyle.Bold),normal=new Font("Tahoma",10);
 readonly ToolTip hint=new ToolTip();
 readonly TextBox box=new TextBox();
 Button mic,mode,copy,send,clear,ui,hide,quit;
 ToolStripMenuItem restoreItem,startItem,langItem,exitItem;
 bool fa,testing,openKey;
 string revealKeys="Ctrl + Shift + M";
 string recordKeys="Ctrl + Alt + Space";
 KeyWindow receiver;
 sealed class KeyWindow:NativeWindow,IDisposable{
  readonly Widget owner;
  public KeyWindow(Widget form){
   owner=form;
   CreateHandle(new CreateParams{Caption="MahaKey hotkeys",Parent=new IntPtr(-3)});
  }
  public void Dispose(){DestroyHandle();}
  protected override void WndProc(ref Message msg){
   if(msg.Msg==0x312){owner.HandleShortcut(msg.WParam.ToInt32());return;}
   base.WndProc(ref msg);
  }
 }
 void HandleShortcut(int id){
  if(id==2){Reveal();return;}
  if(id==1){if(!Visible)Reveal();Toggle();}
 }
 void RegisterKeys(){
  receiver=new KeyWindow(this);
  openKey=RegisterHotKey(receiver.Handle,2,0x4006,0x4D);
  if(!openKey){revealKeys="Ctrl + Shift + F9";openKey=RegisterHotKey(receiver.Handle,2,0x4006,0x78);}
  if(!openKey){revealKeys="Ctrl + Alt + F10";openKey=RegisterHotKey(receiver.Handle,2,0x4003,0x79);}
  hotkey=RegisterHotKey(receiver.Handle,1,0x4003,0x20);
  if(!hotkey){recordKeys="Ctrl + Shift + F8";hotkey=RegisterHotKey(receiver.Handle,1,0x4006,0x77);}
  try{
   var dir=Path.GetDirectoryName(prefs);Directory.CreateDirectory(dir);
   File.WriteAllLines(Path.Combine(dir,"shortcuts.txt"),new[]{"MahaKey 0.1.3","Show = "+(openKey?revealKeys:"Unavailable"),"Record = "+(hotkey?recordKeys:"Unavailable")});
  }catch(IOException){}catch(UnauthorizedAccessException){}
  Localize();
  if(!openKey||!hotkey)State(T("Shortcut busy","میانبر درگیر است"));
  Invalidate();
 }
 string T(string english,string persian){return fa?persian:english;}
 static readonly string StartupLink=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Startup),"MahaKey.lnk");
 static readonly string DesktopLink=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),"MahaKey.lnk");
 NotifyIcon tray;
 string status="Ready",language="en";
 bool busy,hotkey,dragging,exit;
 volatile bool stop,cancel;
 volatile int peak;
 Point drag;
 Ptr target;
 double scale;
 int P(int x){return (int)Math.Round(x*scale);}
 Rectangle Rect(int x,int y,int w,int h){return new Rectangle(P(x),P(y),P(w),P(h));}
 static GraphicsPath Rounded(Rectangle r,int a){
   var g=new GraphicsPath();int d=a*2;
   g.AddArc(r.Left,r.Top,d,d,180,90);g.AddArc(r.Right-d,r.Top,d,d,270,90);
   g.AddArc(r.Right-d,r.Bottom-d,d,d,0,90);g.AddArc(r.Left,r.Bottom-d,d,d,90,90);g.CloseFigure();return g;
 }
 Button Add(string caption,int x,int y,int w,int h,string help,Action callback,bool main=false){
   var b=new Button{Text=caption,Bounds=Rect(x,y,w,h),FlatStyle=FlatStyle.Flat,Font=small,BackColor=main?Aqua:PanelBg,ForeColor=main?Ink:Color.White,TabStop=false,Cursor=Cursors.Hand,AccessibleName=help};
   b.FlatAppearance.BorderSize=0;b.Click+=delegate{callback();};
   using(var shape=Rounded(b.ClientRectangle,P(9)))b.Region=new Region(shape);
   hint.SetToolTip(b,help);Controls.Add(b);return b;
 }
 protected override bool ShowWithoutActivation{get{return true;}}
 protected override void WndProc(ref Message m){
   if(m.Msg==0x21 && box!=null&&!box.Bounds.Contains(PointToClient(Cursor.Position))){m.Result=(Ptr)3;return;}
   if(m.Msg==0x312){
    HandleShortcut(m.WParam.ToInt32());return;
   }
   base.WndProc(ref m);
 }
 void Save(){
   if(testing)return;
   try{Directory.CreateDirectory(Path.GetDirectoryName(prefs));File.WriteAllLines(prefs,new[]{Left.ToString(),Top.ToString(),language,fa?"fa":"en"});}catch(IOException){}catch(UnauthorizedAccessException){}
 }
 Point Clamp(Point p){
   var r=Screen.FromPoint(new Point(p.X+Width/2,p.Y+Height/2)).WorkingArea;
   return new Point(Math.Max(r.Left,Math.Min(r.Right-Width,p.X)),Math.Max(r.Top,Math.Min(r.Bottom-Height,p.Y)));
 }
 void State(string s){status=s;Invalidate();}
 void Reveal(){
   Location=Clamp(Location);WindowState=FormWindowState.Normal;Show();TopMost=true;BringToFront();Invalidate();
 }
 void HideToTray(){if(busy){State(T("Stop recording first","اول ضبط را متوقف کن"));return;}Save();Hide();}
 void LabelButton(Button b,string label,string help){
   b.Text=label;b.AccessibleName=help;hint.SetToolTip(b,help);
 }
 void SetMode(){
   string caption=language=="en"?T("English","انگلیسی"):language=="fa"?T("Persian","فارسی"):T("Persian only","فقط فارسی");
   LabelButton(mode,caption+"  ▾",T("Speech language • English, Persian (bilingual) or Persian only","زبان گفتار • انگلیسی، فارسی با مدل دوزبانه یا فقط فارسی"));
   box.RightToLeft=language=="en"?RightToLeft.No:RightToLeft.Yes;
 }
 void ChooseSpeech(){
   if(busy)return;
   var menu=new ContextMenuStrip();
   menu.RightToLeft=fa?RightToLeft.Yes:RightToLeft.No;
   foreach(var value in new[]{"en","fa","fa-only"}){
    string code=value;
    var item=new ToolStripMenuItem(code=="en"?T("English","انگلیسی"):code=="fa"?T("Persian (bilingual model)","فارسی (مدل دوزبانه)"):T("Persian only","فقط فارسی"));
    item.Checked=code==language;
    item.Click+=delegate{language=code;SetMode();Save();State(T("Ready","آماده"));};menu.Items.Add(item);
   }
   menu.Closed+=delegate{BeginInvoke(new Action(menu.Dispose));};menu.Show(mode,new Point(0,mode.Height));
 }
 bool AutoEnabled(){
   try{return File.Exists(StartupLink)&&ShellLink.Matches(StartupLink,Application.ExecutablePath);}catch{return false;}
 }
 void ToggleStartup(){
   try{
    bool enable=!AutoEnabled();
    if(!ShellLink.Startup(StartupLink,Application.ExecutablePath,enable))throw new IOException();
    startItem.Checked=AutoEnabled();
    if(startItem.Checked!=enable)throw new IOException();
    State(enable?T("Startup enabled","اجرای خودکار روشن"):T("Startup disabled","اجرای خودکار خاموش"));
   }catch{Reveal();State(T("Startup unavailable","خطای اجرای خودکار"));}
 }
 void Localize(){
   LabelButton(ui,fa?"EN":"FA",fa?"Switch interface to English":"Switch interface to Persian • فارسی");
   LabelButton(hide,"—",T("Hide in system tray","جمع کردن کنار ساعت"));
   LabelButton(quit,"×",T("Hide • exit from the tray menu","پنهان کردن • خروج از منوی کنار ساعت"));
   LabelButton(mic,T("Record","ضبط"),T("Start or stop","ضبط یا توقف")+(hotkey?" • "+recordKeys:""));
   LabelButton(send,T("Insert","درج متن"),T("Insert into the selected field","درج در کادر انتخاب‌شده"));
   LabelButton(copy,T("Copy","کپی"),T("Copy text","کپی متن"));
   LabelButton(clear,T("Clear","پاک کردن"),T("Clear text or cancel recording","پاک کردن متن یا لغو ضبط"));
   box.AccessibleName=T("Editable transcript","متن قابل ویرایش");
   if(tray!=null){
    tray.ContextMenuStrip.RightToLeft=fa?RightToLeft.Yes:RightToLeft.No;
    restoreItem.Text=T("Show MahaKey","نمایش مهاکی")+(openKey?"    "+revealKeys:"");
    startItem.Text=T("Start with Windows","اجرا هنگام ورود به ویندوز");
    langItem.Text=T("Interface • فارسی","زبان رابط • English");
    exitItem.Text=T("Exit","خروج");
   }
   SetMode();Buttons();State(T("Ready","آماده"));
 }
 void ChangeUi(){if(!busy){fa=!fa;Localize();Save();}}
 public Widget(bool test=false,bool startHidden=false){
   testing=test;
   AutoScaleMode=AutoScaleMode.None;FormBorderStyle=FormBorderStyle.None;Text="MahaKey";
   BackColor=Ink;ForeColor=Color.White;DoubleBuffered=true;ShowInTaskbar=false;TopMost=true;
   using(var g=CreateGraphics())scale=g.DpiX/96.0;
   ClientSize=new Size(P(392),P(242));StartPosition=FormStartPosition.Manual;
   using(var shape=Rounded(ClientRectangle,P(20)))Region=new Region(shape);
   var area=Screen.PrimaryScreen.WorkingArea; Location=Clamp(new Point(area.Right-Width-P(30),area.Bottom-Height-P(45)));
   if(!test&&File.Exists(prefs))try{
     var saved=File.ReadAllLines(prefs);
     if(saved.Length>=3){
      Location=Clamp(new Point(int.Parse(saved[0]),int.Parse(saved[1])));
      if(saved[2]=="en"||saved[2]=="fa"||saved[2]=="fa-only")language=saved[2];
      fa=saved.Length>3&&saved[3]=="fa";
     }
   }catch(Exception){}
   ui=Add("",244,10,58,27,"",ChangeUi);ui.Name="Interface";
   hide=Add("",310,10,30,27,"",HideToTray);
   quit=Add("",348,10,30,27,"",HideToTray);quit.Name="Hide";
   mode=Add("",14,51,119,37,"",ChooseSpeech);mode.Name="Speech";
   mic=Add("",275,51,103,37,"",Toggle,true);mic.Name="Record";
   box.Multiline=true;box.BorderStyle=BorderStyle.None;box.BackColor=PanelBg;box.ForeColor=Color.White;
   box.Font=new Font("Tahoma",11);box.Bounds=Rect(25,110,342,51);box.ScrollBars=ScrollBars.None;box.MaxLength=0;
   box.MouseWheel+=delegate(object sender, MouseEventArgs e){if(box.Lines.Length>0)ScrollText(box.Handle,0xb6,Ptr.Zero,(Ptr)(e.Delta>0?-2:2));};Controls.Add(box);
   send=Add("",275,181,103,32,"",Insert,true);
   copy=Add("",191,181,76,32,"",delegate{
     if(box.TextLength==0){State(T("No text","متن خالی است"));return;}
     try{Clipboard.SetText(box.Text);State(T("Copied","کپی شد"));}catch(ExternalException){State(T("Clipboard busy","کلیپ‌بورد درگیر است"));}
   });
   clear=Add("",14,181,89,32,"",delegate{
     if(busy){cancel=stop=true;State(T("Cancelling…","لغو ضبط…"));}else{box.Clear();State(T("Ready","آماده"));}
   });clear.Name="Clear";
   box.TextChanged+=delegate{Buttons();};Localize();
   MouseDown+=delegate(object o,MouseEventArgs a){if(a.Y<P(44)&&a.Button==MouseButtons.Left){dragging=Capture=true;drag=a.Location;}};
   MouseMove+=delegate(object o,MouseEventArgs a){if(dragging)Location=Clamp(new Point(Cursor.Position.X-drag.X,Cursor.Position.Y-drag.Y));};
   MouseUp+=delegate{if(dragging){dragging=Capture=false;Save();}};
   if(test)return;
   var menu=new ContextMenuStrip();
   restoreItem=new ToolStripMenuItem();startItem=new ToolStripMenuItem();langItem=new ToolStripMenuItem();exitItem=new ToolStripMenuItem();
   menu.Items.AddRange(new ToolStripItem[]{restoreItem,langItem,startItem,new ToolStripSeparator(),exitItem});
   restoreItem.Click+=delegate{Reveal();};langItem.Click+=delegate{ChangeUi();};
   startItem.Click+=delegate{ToggleStartup();};exitItem.Click+=delegate{Close();};
   menu.Opening+=delegate{startItem.Checked=AutoEnabled();langItem.Enabled=!busy;};
   tray=new NotifyIcon{Icon=Icon.ExtractAssociatedIcon(Application.ExecutablePath),Visible=true,Text="MahaKey",ContextMenuStrip=menu};
   tray.MouseClick+=delegate(object o,MouseEventArgs e){if(e.Button==MouseButtons.Left)Reveal();};
   Localize();
   Shown+=delegate{
    RegisterKeys();
    if(startHidden)Hide();
   };
   var timer=new System.Windows.Forms.Timer{Interval=75};timer.Tick+=delegate{if(busy)Invalidate(Rect(135,48,138,45));};timer.Start();
   FormClosing+=delegate(object o,FormClosingEventArgs e){
     if(busy){cancel=stop=exit=true;e.Cancel=true;return;}
     timer.Dispose();Save();if(receiver!=null){if(hotkey)UnregisterHotKey(receiver.Handle,1);if(openKey)UnregisterHotKey(receiver.Handle,2);receiver.Dispose();}tray.Visible=false;tray.Dispose();
   };
 }
 void Buttons(){ui.Enabled=mode.Enabled=!busy;copy.Enabled=send.Enabled=!busy;box.ReadOnly=busy;clear.Text=busy?T("Cancel","لغو"):T("Clear","پاک کردن");}
 protected override void OnPaint(PaintEventArgs e){
   base.OnPaint(e);var g=e.Graphics;g.SmoothingMode=SmoothingMode.AntiAlias;
   using(var pen=new Pen(Aqua,P(3))){pen.StartCap=pen.EndCap=LineCap.Round;int[] h={3,7,10,5,2};
     for(int i=0;i<5;i++)g.DrawLine(pen,P(18+i*5),P(23-h[i]),P(18+i*5),P(23+h[i]));
   }
   var flags=TextFormatFlags.VerticalCenter|TextFormatFlags.NoPadding|TextFormatFlags.EndEllipsis|TextFormatFlags.SingleLine;
   TextRenderer.DrawText(g,"MahaKey",small,Rect(48,8,76,29),Color.White,flags);
   TextRenderer.DrawText(g,status,normal,Rect(113,8,123,29),Aqua,flags|TextFormatFlags.Right);
   using(var shape=Rounded(Rect(14,98,364,73),P(10)))using(var brush=new SolidBrush(PanelBg))g.FillPath(brush,shape);
   TextRenderer.DrawText(g,openKey?T("Show","نمایش")+"   "+revealKeys:T("Show via tray","نمایش از کنار ساعت"),small,Rect(14,215,175,24),Muted,flags);
   TextRenderer.DrawText(g,hotkey?T("Record","ضبط")+"   "+recordKeys:T("Record key unavailable","میانبر ضبط درگیر است"),small,Rect(181,215,197,24),Muted,flags|TextFormatFlags.Right);
   if(!busy)using(var pen=new Pen(Color.FromArgb(53,118,138),P(2))){
    pen.StartCap=pen.EndCap=LineCap.Round;
    int[] bars={1,2,4,3,6,9,5,3,6,4,8,11,6,4,7,4,2,4,2,1};
    for(int i=0;i<bars.Length;i++)g.DrawLine(pen,P(157+i*5),P(69-bars[i]),P(157+i*5),P(69+bars[i]));
   }
   else using(var pen=new Pen(Aqua,P(3))){
    pen.StartCap=pen.EndCap=LineCap.Round;
    for(int i=0;i<20;i++){int h=1+(int)(peak*(.55+.45*Math.Sin(Environment.TickCount/115.0+i*1.5)));g.DrawLine(pen,P(147+i*6),P(69-h),P(147+i*6),P(69+h));}
   }
 }
 void Insert(){
   if(String.IsNullOrWhiteSpace(box.Text)){State(T("No text","ابتدا متن را آماده کن"));return;}
   Ptr now=GetForegroundWindow();
   if(now==Ptr.Zero||now==Handle){State(T("Select a field","کادر مقصد را انتخاب کن"));return;}
   if(now!=target){target=now;State(T("Insert again","تأیید مقصد • دوباره درج"));return;}
   try{
    var el=AutomationElement.FocusedElement;
    if(el==null||el.Current.IsPassword||!el.Current.IsKeyboardFocusable||
       (el.Current.ControlType!=ControlType.Edit&&el.Current.ControlType!=ControlType.Document&&el.Current.ControlType!=ControlType.ComboBox)){
      State(T("Use Copy","درج امن نیست • کپی"));return;
    }
    string t=box.Text.Replace("\r","").Replace('\n',' ').Replace('\t',' ');
    var entries=new Input[t.Length*2];
    for(int i=0;i<t.Length;i++){entries[2*i]=new Input{type=1,ch=t[i],flags=4};entries[2*i+1]=new Input{type=1,ch=t[i],flags=6};}
    if(now!=GetForegroundWindow()||!el.Equals(AutomationElement.FocusedElement)||Control.ModifierKeys!=Keys.None){State(T("Focus changed","مقصد تغییر کرد"));return;}
    State(SendInput((uint)entries.Length,entries,40)==entries.Length?T("Inserted","ارسال شد"):T("Check insertion","درج ناقص • بررسی کن"));
   }catch(Exception){State(T("Use Copy","درج ممکن نیست • کپی"));}
 }
 void Post(Action action){BeginInvoke(action);}
 void Toggle(){
   if(busy){stop=true;mic.Enabled=false;State(T("Finishing…","تکمیل متن…"));return;}
   target=GetForegroundWindow();string previous=box.Text;string current=language;
   busy=true;stop=cancel=false;Buttons();mic.Text=T("Stop","توقف");State(T("Preparing…","آماده‌سازی…"));
   var worker=new Thread(new ThreadStart(delegate{
     string result="",message=T("No speech","گفتاری تشخیص داده نشد");
     try{
      using(var engine=new Speech(current))
      using(var chunks=new BlockingCollection<float[]>(1000)){
       if(!stop){
        Exception failure=null;
        var capture=new Thread(new ThreadStart(delegate{
          try{using(var input=new Mic()){
           Post(delegate{if(!stop)State(T("Listening","در حال شنیدن"));});var watch=Stopwatch.StartNew();
           while(!stop&&watch.Elapsed.TotalMinutes<5){
            var frame=input.Next(false);if(frame==null){Thread.Sleep(5);continue;}
            float level=0;foreach(var sample in frame)level=Math.Max(level,Math.Abs(sample));peak=(int)Math.Min(15,level*60);
            if(!chunks.TryAdd(frame))throw new IOException(T("Audio too fast","پردازش کند بود • تکرار کن"));
           }
           input.Stop();
           for(int i=0;i<32&&!cancel;i++){var rest=input.Next(true);if(rest==null)break;if(!chunks.TryAdd(rest))throw new IOException(T("Buffer full","صف صدا پر شد"));}
           Post(delegate{if(!cancel)State(T("Finishing…","تکمیل متن…"));});
          }}catch(Exception e){failure=e;}finally{chunks.CompleteAdding();}
        }));capture.IsBackground=true;capture.Start();
        try{
         foreach(var frame in chunks.GetConsumingEnumerable()){
          if(cancel)break;
          var part=engine.Push(frame);if(part!=null)Post(delegate{if(!cancel)Display(previous,part);});
         }
        }finally{stop=true;capture.Join();}
        if(failure!=null)throw failure;
        if(!cancel){result=engine.Finish();if(result.Length>0)message=T("Text ready","متن آماده است");}
       }
      }
     }catch(IOException e){message=fa?e.Message:T("Check mic or files","میکروفون یا فایل‌ها");}
      catch(InvalidDataException e){message=fa?e.Message:"Check model";}
      catch(Exception){message=T("Engine error","خطای موتور • فایل‌ها را بررسی کن");}
     Post(delegate{
       busy=false;peak=0;mic.Enabled=true;mic.Text=T("Record","ضبط");
       Display(previous,cancel?"":result);Buttons();State(cancel?T("Cancelled","لغو شد"):message);if(exit)Close();
     });
   }),16*1024*1024);
   worker.IsBackground=true;worker.Start();
 }
 void Display(string previous,string result){
   box.Text=previous+(previous.Length>0&&result.Length>0?" ":"")+result.Replace("\r\n","\n").Replace("\n","\r\n");
   box.SelectionStart=box.TextLength;box.ScrollToCaret();
 }
 [DllImport("kernel32.dll",SetLastError=true)]static extern bool SetDefaultDllDirectories(uint flags);
 [DllImport("user32.dll")]static extern bool SetProcessDPIAware();
 [STAThread]static int Main(string[] args){
   if(!SetDefaultDllDirectories(0xA00))return 2;
   SetProcessDPIAware();Application.EnableVisualStyles();
   if(args.Length==2&&(args[0]=="--preview"||args[0]=="--preview-fa")){
    using(var w=new Widget(true))using(var b=new Bitmap(w.Width,w.Height)){w.openKey=w.hotkey=true;if(args[0]=="--preview-fa")w.ChangeUi();w.Location=new Point(-8000,-8000);w.Show();Application.DoEvents();w.DrawToBitmap(b,w.ClientRectangle);b.Save(args[1],System.Drawing.Imaging.ImageFormat.Png);}return 0;
   }
   bool background=args.Length==1&&args[0]=="--startup";
   bool created;
   using(var guard=new Mutex(true,@"Local\Mahamir.MahaKey.Widget",out created)){
    if(!created){if(background)return 0;
      try{using(var active=EventWaitHandle.OpenExisting(@"Local\Mahamir.MahaKey.Restore"))active.Set();}
      catch(WaitHandleCannotBeOpenedException){MessageBox.Show("MahaKey is already running. Use the tray icon.\nمهاکی باز است. از کنار ساعت روی نماد آن کلیک کنید.","MahaKey");}
      return 0;
    }
    try{
     string path=Path.Combine(AppDomain.CurrentDomain.BaseDirectory,"tinyasr.dll");
     using(var file=new FileStream(path,FileMode.Open,FileAccess.Read,FileShare.Read))
     using(var sha=System.Security.Cryptography.SHA256.Create()){
      if(BitConverter.ToString(sha.ComputeHash(file)).Replace("-","").ToLowerInvariant()!="91ad9b8e19876b635d24614db23c52fd886636626c5d15a6300a23e1228ae76a")
       throw new InvalidDataException("موتور صدا با نسخهٔ اصلی یکسان نیست.");
      using(var signal=new EventWaitHandle(false,EventResetMode.AutoReset,@"Local\Mahamir.MahaKey.Restore"))
      using(var check=new System.Windows.Forms.Timer{Interval=350})
      using(var widget=new Widget(false,background)){
       check.Tick+=delegate{if(signal.WaitOne(0)){widget.Reveal();}};
       check.Start();Application.Run(widget);
      }
     }
    }catch(Exception err){MessageBox.Show("Cannot start MahaKey. Check your installation.\nامکان راه‌اندازی مهاکی وجود ندارد. بسته را بررسی کنید.\n"+err.Message,"MahaKey",MessageBoxButtons.OK,MessageBoxIcon.Error);return 1;}
   }return 0;
 }
}
