// Dumper bytecode (ASM internal JDK): java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/Dump.java kelas.class > hasil.dump
// Format per baris: metode #indeks OPCODE operand. INT 16 X = bipush X, INT 17 X = sipush X.
import jdk.internal.org.objectweb.asm.*;
import java.nio.file.*;
public class Dump {
  public static void main(String[] a) throws Exception {
    byte[] b = Files.readAllBytes(Paths.get(a[0]));
    new ClassReader(b).accept(new ClassVisitor(Opcodes.ASM9) {
      public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
        return new MethodVisitor(Opcodes.ASM9) {
          int idx=0;
          void p(String s){ System.out.println(name+desc+" #"+(idx++)+" "+s); }
          public void visitInsn(int op){ p("INSN "+op); }
          public void visitIntInsn(int op,int v){ p("INT "+op+" "+v); }
          public void visitVarInsn(int op,int v){ p("VAR "+op+" "+v); }
          public void visitTypeInsn(int op,String t){ p("TYPE "+op+" "+t); }
          public void visitFieldInsn(int op,String o,String n,String d){ p("FIELD "+op+" "+o+"."+n+" "+d); }
          public void visitMethodInsn(int op,String o,String n,String d,boolean i){ p("CALL "+op+" "+o+"."+n+d); }
          public void visitLdcInsn(Object v){ p("LDC "+v); }
          public void visitJumpInsn(int op,Label l){ p("JUMP "+op); }
          public void visitIincInsn(int v,int i){ p("IINC "+v+" "+i); }
          public void visitMultiANewArrayInsn(String d,int n){ p("MULTIANEW "+d+" dims="+n); }
          public void visitTableSwitchInsn(int lo,int hi,Label d,Label... l){ p("TABLESWITCH"); }
          public void visitLookupSwitchInsn(Label d,int[] k,Label[] l){ p("LOOKUPSWITCH"); }
        };
      }
    }, 0);
  }
}
