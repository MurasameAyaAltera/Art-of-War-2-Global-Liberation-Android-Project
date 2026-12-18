import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
public class Ctx { public static void main(String[] a) throws Exception { var z=new ZipFile(a[0]);
 for(int k=1;k<a.length;k++){ String[] p=a[k].split("#"); String cn=p[0].substring(0,p[0].indexOf('.')), mn=p[0].substring(p[0].indexOf('.')+1); int at=Integer.parseInt(p[1]);
  ClassNode c=new ClassNode(); new ClassReader(z.getInputStream(z.getEntry(cn+".class"))).accept(c,0);
  for(MethodNode m:c.methods) if((m.name+m.desc).equals(mn)){ AbstractInsnNode[] in=m.instructions.toArray(); StringBuilder s=new StringBuilder(a[k]+": "); int n=0,j=at; while(j>0&&n<16){j--; if(in[j].getOpcode()>=0)n++;} n=0;
   for(;j<in.length&&n<20;j++){ AbstractInsnNode x=in[j]; int o=x.getOpcode(); if(o<0)continue; n++; String t=x instanceof FieldInsnNode f?f.owner+"."+f.name:x instanceof IntInsnNode v?""+v.operand:x instanceof VarInsnNode v?(o>=54?"st":"ld")+v.var:x instanceof MethodInsnNode q?q.name+q.desc:x instanceof LdcInsnNode l?""+l.cst:x instanceof IincInsnNode ii?"iinc"+ii.var:x instanceof JumpInsnNode?"jmp":Printer(o);
    s.append(j==at?"[["+t+"]]":t).append(' '); } System.out.println(s);} } }
 static String Printer(int o){ String[] N={"nop","null","m1","0","1","2","3","4","5"}; if(o<9)return N[o]; return switch(o){case 46->"iaload";case 50->"aaload";case 51->"baload";case 53->"saload";case 79->"iastore";case 84->"bastore";case 86->"sastore";case 89->"dup";case 92->"dup2";case 96->"+";case 100->"-";case 104->"*";case 108->"/";case 112->"%";case 116->"neg";case 126->"&";case 145->"i2b";case 147->"i2s";case 172->"ireturn";case 177->"return";case 87->"pop";default->"op"+o;}; } }
