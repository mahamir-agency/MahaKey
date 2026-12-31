using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Runtime.InteropServices.ComTypes;
using System.Text;

[ComImport, Guid("00021401-0000-0000-C000-000000000046")]
class NativeLink {}
[ComImport, Guid("000214F9-0000-0000-C000-000000000046"),InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IShellLinkW {
 void GetPath([Out,MarshalAs(UnmanagedType.LPWStr)]StringBuilder path,int count,IntPtr data,uint flags);
 void GetIDList(out IntPtr ptr);
 void SetIDList(IntPtr ptr);
 void GetDescription(IntPtr text,int count);
 void SetDescription([MarshalAs(UnmanagedType.LPWStr)]string text);
 void GetWorkingDirectory(IntPtr text,int count);
 void SetWorkingDirectory([MarshalAs(UnmanagedType.LPWStr)]string dir);
 void GetArguments(IntPtr text,int count);
 void SetArguments([MarshalAs(UnmanagedType.LPWStr)]string args);
 void GetHotkey(out ushort code);
 void SetHotkey(ushort code);
 void GetShowCmd(out int flag);
 void SetShowCmd(int flag);
 void GetIconLocation(IntPtr path,int count,out int index);
 void SetIconLocation([MarshalAs(UnmanagedType.LPWStr)]string path,int index);
 void SetRelativePath([MarshalAs(UnmanagedType.LPWStr)]string path,uint reserved);
 void Resolve(IntPtr hwnd,uint flags);
 void SetPath([MarshalAs(UnmanagedType.LPWStr)]string path);
}
static class ShellLink {
 internal static bool Matches(string filename,string target){
  var link=(IShellLinkW)new NativeLink();
  try{
   ((IPersistFile)link).Load(filename,0);
   var path=new StringBuilder(32768);
   link.GetPath(path,path.Capacity,IntPtr.Zero,4);
   return String.Equals(path.ToString(),target,StringComparison.OrdinalIgnoreCase);
  }finally{Marshal.FinalReleaseComObject(link);}
 }
 internal static bool Startup(string file,string target,bool enable){
  if(File.Exists(file)){
   if((File.GetAttributes(file)&FileAttributes.ReparsePoint)!=0||!Matches(file,target))return false;
   if(!enable){File.Delete(file);return true;}
  }
  if(!enable)return true;
  return Create(file,target,true);
 }
 internal static bool Create(string filename,string target,bool startup=false){
  var link=(IShellLinkW)new NativeLink();
  try{
   link.SetPath(target);link.SetWorkingDirectory(Path.GetDirectoryName(target));
   link.SetArguments(startup?"--startup":"");
   if(!startup)link.SetHotkey(0x064D);
   link.SetDescription(startup?"MahaKey • Start with Windows":"MahaKey • Ctrl + Alt + M");link.SetIconLocation(target,0);link.SetShowCmd(1);
   ((IPersistFile)link).Save(filename,true);
  }finally{Marshal.FinalReleaseComObject(link);}
  return Matches(filename,target);
 }
}
