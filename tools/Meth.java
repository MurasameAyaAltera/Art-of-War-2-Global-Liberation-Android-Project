import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
public class Meth { public static void main(String[] a) throws Exception { var z=new ZipFile(a[0]);
 for(var e:Collections.list(z.entries())){ if(!e.getName().endsWith(".class"))continue; ClassNode c=new ClassNode(); new ClassReader(z.getInputStream(e)).accept(c,0);
  for(MethodNode m:c.methods){ Type[] at=Type.getArgumentTypes(m.desc); boolean b=Type.getReturnType(m.desc)==Type.BYTE_TYPE; for(Type t:at) if(t==Type.BYTE_TYPE) b=true; if(b) {
    int n=0; for(var cc:z.stream().toList()) {} System.out.println(c.name+"."+m.name+m.desc); } }
  for(FieldNode f:c.fields) if(f.desc.equals("B")&&(c.name.equals("e")||c.name.equals("h")||c.name.equals("a"))) System.out.print(c.name+"."+f.name+" "); } } }
