import java.io.*; import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*; import jdk.internal.org.objectweb.asm.tree.analysis.*;
public class Sites2 {
  static Set<String> TRACK = Set.of("e.eu","h.F","a.el");
  static class Ctx { MethodNode mn; Frame<SourceValue>[] fr; Set<Integer> consts=new TreeSet<>(); Set<String> opaque=new TreeSet<>(); Set<AbstractInsnNode> seen=new HashSet<>(); }
  public static void main(String[] a) throws Exception {
    ZipFile z = new ZipFile(a[0]);
    for (var en = z.entries(); en.hasMoreElements();) {
      ZipEntry ze = en.nextElement(); if (!ze.getName().endsWith(".class")) continue;
      ClassNode cn = new ClassNode(); new ClassReader(z.getInputStream(ze)).accept(cn, 0);
      for (MethodNode mn : cn.methods) {
        if (mn.instructions.size()==0) continue;
        Frame<SourceValue>[] fr;
        try { fr = new Analyzer<>(new SourceInterpreter()).analyze(cn.name, mn); } catch (Exception ex) { continue; }
        for (int i=0;i<mn.instructions.size();i++) {
          AbstractInsnNode in = mn.instructions.get(i); int op = in.getOpcode();
          if (op!=Opcodes.BALOAD && op!=Opcodes.BASTORE) continue;
          Frame<SourceValue> f = fr[i]; if (f==null) continue;
          int sz=f.getStackSize(); int idxPos = op==Opcodes.BALOAD? sz-1 : sz-2; int arrPos = idxPos-1;
          String arr = describe(f.getStack(arrPos));
          Ctx c = new Ctx(); c.mn=mn; c.fr=fr; walk(f.getStack(idxPos), c, 0);
          boolean has101=false; for (int k: c.consts) if (k>=101) has101=true;
          boolean tracked = TRACK.contains(arr);
          if (tracked || has101)
            System.out.println((tracked?"T ":"? ")+cn.name+"."+mn.name+mn.desc+"#"+i+" "+(op==Opcodes.BALOAD?"LD":"ST")+" arr="+arr+" k="+c.consts+" opq="+c.opaque);
        }
      }
    }
  }
  static String describe(SourceValue v) {
    StringBuilder sb=new StringBuilder();
    for (AbstractInsnNode s : v.insns) {
      if (s instanceof FieldInsnNode fi) sb.append(fi.owner+"."+fi.name); else sb.append(s.getOpcode()==Opcodes.ALOAD? "local"+((VarInsnNode)s).var : "op"+s.getOpcode());
      sb.append("|");
    }
    String r=sb.toString(); return r.endsWith("|")? r.substring(0,r.length()-1):r;
  }
  static void walk(SourceValue v, Ctx c, int d) {
    if (d>40) { c.opaque.add("DEEP"); return; }
    for (AbstractInsnNode s : v.insns) {
      if (!c.seen.add(s)) continue;
      int op=s.getOpcode(); int idx=c.mn.instructions.indexOf(s); Frame<SourceValue> f=c.fr[idx];
      if (op>=Opcodes.ICONST_M1 && op<=Opcodes.ICONST_5) c.consts.add(op-Opcodes.ICONST_0);
      else if (op==Opcodes.BIPUSH||op==Opcodes.SIPUSH) c.consts.add(((IntInsnNode)s).operand);
      else if (op==Opcodes.LDC && ((LdcInsnNode)s).cst instanceof Integer n) c.consts.add(n);
      else if (f==null) continue;
      else if (op==Opcodes.IADD||op==Opcodes.ISUB||op==Opcodes.IMUL||op==Opcodes.IDIV||op==Opcodes.IREM||op==Opcodes.ISHL||op==Opcodes.ISHR||op==Opcodes.IAND||op==Opcodes.IOR) {
        int sz=f.getStackSize(); walk(f.getStack(sz-1),c,d+1); walk(f.getStack(sz-2),c,d+1);
      } else if (op==Opcodes.INEG||op==Opcodes.I2B||op==Opcodes.I2S||op==Opcodes.I2C) { walk(f.getStack(f.getStackSize()-1),c,d+1); }
      else if (op==Opcodes.ILOAD) {
        SourceValue lv=f.getLocal(((VarInsnNode)s).var);
        for (AbstractInsnNode d2 : lv.insns) {
          if (d2 instanceof VarInsnNode vi && vi.getOpcode()==Opcodes.ISTORE) { int j=c.mn.instructions.indexOf(d2); Frame<SourceValue> g=c.fr[j]; if (g!=null) walk(g.getStack(g.getStackSize()-1),c,d+1); }
          else if (d2 instanceof IincInsnNode) c.opaque.add("IINC");
          else c.opaque.add("PARAM/other");
        }
        if (lv.insns.isEmpty()) c.opaque.add("PARAM");
      }
      else if (op==Opcodes.GETFIELD||op==Opcodes.GETSTATIC) { FieldInsnNode fi=(FieldInsnNode)s; c.opaque.add("F:"+fi.owner+"."+fi.name); }
      else if (op>=Opcodes.INVOKEVIRTUAL && op<=Opcodes.INVOKEDYNAMIC) { MethodInsnNode mi=(MethodInsnNode)s; c.opaque.add("C:"+mi.owner+"."+mi.name+mi.desc); }
      else if (op>=Opcodes.IALOAD && op<=Opcodes.SALOAD) { c.opaque.add("ARR"+op); }
      else c.opaque.add("op"+op);
    }
  }
}
