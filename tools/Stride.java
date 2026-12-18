import java.io.*; import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*; import jdk.internal.org.objectweb.asm.tree.analysis.*;
/** Stride tabel entitas 101 -> 201. Pakai: Stride in.jar out.jar [--dry] */
public class Stride {
  static final int OLD=101, NEW=201;
  static Set<String> TRACK = Set.of("e.eu","h.F","a.el");
  static Set<String> HELPERS = Set.of("sted","zs");   // parameter [B = tabel entitas
  static class Ctx { MethodNode mn; Frame<SourceValue>[] fr; List<AbstractInsnNode> cs=new ArrayList<>(); Set<AbstractInsnNode> seen=new HashSet<>(); }
  static int conv(int c){ return c>=OLD ? (c/OLD)*NEW + c%OLD : c; }
  public static void main(String[] a) throws Exception {
    boolean dry = a.length>2; int total=0, changed=0;
    ZipFile z = new ZipFile(a[0]);
    ZipOutputStream zo = dry? null : new ZipOutputStream(new FileOutputStream(a[1]));
    for (var en = z.entries(); en.hasMoreElements();) {
      ZipEntry ze = en.nextElement(); byte[] data = z.getInputStream(ze).readAllBytes();
      if (ze.getName().endsWith(".class")) {
        ClassNode cn = new ClassNode(); new ClassReader(data).accept(cn, 0);
        boolean mod=false;
        for (MethodNode mn : cn.methods) {
          if (mn.instructions.size()==0) continue;
          Frame<SourceValue>[] fr;
          try { fr = new Analyzer<>(new SourceInterpreter()).analyze(cn.name, mn); } catch (Exception ex) { continue; }
          Set<AbstractInsnNode> todo = new LinkedHashSet<>();
          for (int i=0;i<mn.instructions.size();i++) {
            AbstractInsnNode in = mn.instructions.get(i); int op=in.getOpcode();
            if (op!=Opcodes.BALOAD && op!=Opcodes.BASTORE) continue;
            Frame<SourceValue> f=fr[i]; if (f==null) continue;
            int sz=f.getStackSize(); int idxPos= op==Opcodes.BALOAD? sz-1: sz-2;
            boolean ok = TRACK.contains(desc(f.getStack(idxPos-1)));
            if (!ok && HELPERS.contains(cn.name) && desc(f.getStack(idxPos-1)).startsWith("local") && isParamArr(mn, desc(f.getStack(idxPos-1)))) ok=true;
            if (!ok) continue;
            Ctx c=new Ctx(); c.mn=mn; c.fr=fr; walk(f.getStack(idxPos), c, 0);
            for (AbstractInsnNode k : c.cs) if (value(k)>=OLD) todo.add(k);
          }
          for (AbstractInsnNode k : todo) {
            int v=value(k), nv=conv(v); total++;
            System.out.println((dry?"DRY ":"PATCH ")+cn.name+"."+mn.name+mn.desc+"#"+mn.instructions.indexOf(k)+" "+v+" -> "+nv+(v%OLD!=0?"  (non-kelipatan)":""));
            if (!dry) { mn.instructions.set(k, push(nv)); mod=true; changed++; }
          }
          if (cn.name.equals("a") && mn.name.equals("<init>")) for (AbstractInsnNode in : mn.instructions.toArray()) {
            if (in.getOpcode()==Opcodes.SIPUSH && ((IntInsnNode)in).operand==7272) { System.out.println("ALLOC a.<init> 7272 -> "+72*NEW); if(!dry){ mn.instructions.set(in, push(72*NEW)); mod=true; } } }
        }
        if (mod) { ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS); cn.accept(cw); data=cw.toByteArray(); }
      }
      if (!dry) { ZipEntry ne=new ZipEntry(ze.getName()); zo.putNextEntry(ne); zo.write(data); zo.closeEntry(); }
    }
    if (!dry) zo.close();
    System.out.println("situs konstanta: "+total);
  }
  static boolean isParamArr(MethodNode mn, String d){ int v=Integer.parseInt(d.substring(5)); return Type.getArgumentTypes(mn.desc).length>0 && v<Type.getArgumentTypes(mn.desc).length+((mn.access&Opcodes.ACC_STATIC)!=0?0:1) && mn.desc.contains("[B"); }
  static AbstractInsnNode push(int v){ return (v>=-128&&v<=127)? new IntInsnNode(Opcodes.BIPUSH,v) : (v<=32767? new IntInsnNode(Opcodes.SIPUSH,v) : new LdcInsnNode(v)); }
  static int value(AbstractInsnNode s){ int op=s.getOpcode(); if (op>=Opcodes.ICONST_M1&&op<=Opcodes.ICONST_5) return op-Opcodes.ICONST_0; if (op==Opcodes.BIPUSH||op==Opcodes.SIPUSH) return ((IntInsnNode)s).operand; return (Integer)((LdcInsnNode)s).cst; }
  static String desc(SourceValue v){ StringBuilder sb=new StringBuilder(); for (AbstractInsnNode s:v.insns){ if (s instanceof FieldInsnNode fi) sb.append(fi.owner+"."+fi.name); else sb.append(s.getOpcode()==Opcodes.ALOAD? "local"+((VarInsnNode)s).var:"op"+s.getOpcode()); sb.append("|"); } String r=sb.toString(); return r.endsWith("|")?r.substring(0,r.length()-1):r; }
  static void walk(SourceValue v, Ctx c, int d) {
    if (d>40) return;
    for (AbstractInsnNode s : v.insns) {
      if (!c.seen.add(s)) continue;
      int op=s.getOpcode(); int idx=c.mn.instructions.indexOf(s); Frame<SourceValue> f=c.fr[idx];
      if ((op>=Opcodes.ICONST_M1&&op<=Opcodes.ICONST_5)||op==Opcodes.BIPUSH||op==Opcodes.SIPUSH||(op==Opcodes.LDC&&((LdcInsnNode)s).cst instanceof Integer)) c.cs.add(s);
      else if (f==null) continue;
      else if (op==Opcodes.IADD||op==Opcodes.ISUB||op==Opcodes.IMUL) { int sz=f.getStackSize(); walk(f.getStack(sz-1),c,d+1); walk(f.getStack(sz-2),c,d+1); }
      else if (op==Opcodes.INEG||op==Opcodes.I2B||op==Opcodes.I2S) walk(f.getStack(f.getStackSize()-1),c,d+1);
      else if (op==Opcodes.ILOAD) { SourceValue lv=f.getLocal(((VarInsnNode)s).var); for (AbstractInsnNode d2: lv.insns) if (d2 instanceof VarInsnNode vi && vi.getOpcode()==Opcodes.ISTORE){ int j=c.mn.instructions.indexOf(d2); Frame<SourceValue> g=c.fr[j]; if(g!=null) walk(g.getStack(g.getStackSize()-1),c,d+1);} }
    }
  }
}
