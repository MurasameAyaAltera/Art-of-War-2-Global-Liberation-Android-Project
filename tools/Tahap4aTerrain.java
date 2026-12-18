import java.io.*; import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*; import jdk.internal.org.objectweb.asm.tree.analysis.*;
/** Tahap 4a: geser kode terrain di e.dS (hunian petak) +100 agar ruang id unit/bangunan 1..200 tidak bentrok.
 *  Pakai (SEKALI, di atas jar s3): Tahap4aTerrain in.jar out.jar [--dry]
 *  Kode yang digeser: 118..123 (tambang), 124..126 (kelas dasar), 127, 128+tile. Kelas 1001..1200 TIDAK disentuh.
 *  zm.tile() sengaja TIDAK diubah (nilainya hanya masuk kelas 1001+, bukan terrain murni).
 *  Format Save tidak berubah (v-221 == v-121 lama). Gagal keras bila jumlah situs != EXPECT. */
public class Tahap4aTerrain {
  static final int EXPECT = 43;
  static Set<String> DS = Set.of("e.dS","h.w","a.cg");
  static Set<Integer> CMP = Set.of(118,121,123,124,127,128), WR = Set.of(121,124,125,126,127,128);
  static Set<Integer> BIN = Set.of(Opcodes.IADD,Opcodes.ISUB,Opcodes.IMUL,Opcodes.IDIV,Opcodes.IREM,Opcodes.IAND,Opcodes.IOR,Opcodes.IXOR,Opcodes.ISHL,Opcodes.ISHR,Opcodes.IUSHR);
  static Set<Integer> UN = Set.of(Opcodes.INEG,Opcodes.I2B,Opcodes.I2S,Opcodes.DUP);
  public static void main(String[] a) throws Exception {
    boolean dry = a.length>2; int total=0;
    ZipFile z = new ZipFile(a[0]);
    ZipOutputStream zo = dry? null : new ZipOutputStream(new FileOutputStream(a[1]));
    for (var en = z.entries(); en.hasMoreElements();) {
      ZipEntry ze = en.nextElement(); byte[] data = z.getInputStream(ze).readAllBytes();
      if (ze.getName().endsWith(".class")) {
        ClassNode cn = new ClassNode(); new ClassReader(data).accept(cn, 0); boolean mod=false;
        for (MethodNode mn : cn.methods) {
          if (mn.instructions.size()==0) continue;
          Set<AbstractInsnNode> sites = find(cn, mn);
          for (AbstractInsnNode k : sites) { int v=val(k); total++; System.out.println((dry?"DRY ":"PATCH ")+cn.name+"."+mn.name+mn.desc+"#"+mn.instructions.indexOf(k)+" "+v+" -> "+(v+100)); if(!dry){ mn.instructions.set(k, push(v+100)); mod=true; } }
        }
        if (mod) { ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS); cn.accept(cw); data=cw.toByteArray(); }
      }
      if (!dry) { ZipEntry ne=new ZipEntry(ze.getName()); zo.putNextEntry(ne); zo.write(data); zo.closeEntry(); }
    }
    if (!dry) zo.close();
    System.out.println("situs: "+total);
    if (total!=EXPECT) { System.err.println("GAGAL: diharapkan "+EXPECT); System.exit(2); }
  }
  static Set<AbstractInsnNode> find(ClassNode cn, MethodNode mn) throws Exception {
    Set<AbstractInsnNode> out = new LinkedHashSet<>();
    Frame<SourceValue>[] fr; try { fr = new Analyzer<>(new SourceInterpreter()).analyze(cn.name, mn); } catch (Exception ex) { return out; }
    InsnList il = mn.instructions; int n = il.size();
    Set<AbstractInsnNode> dsRef = new HashSet<>();
    for (int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); if (in instanceof FieldInsnNode fi && in.getOpcode()==Opcodes.GETFIELD && DS.contains(fi.owner+"."+fi.name)) dsRef.add(in); }
    boolean ch=true; while(ch){ ch=false; for(int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); Frame<SourceValue> f=fr[i]; if(f==null) continue;
      if (in.getOpcode()==Opcodes.ALOAD && !dsRef.contains(in)){ SourceValue lv=f.getLocal(((VarInsnNode)in).var); boolean all=!lv.insns.isEmpty(); for(AbstractInsnNode s:lv.insns){ if(!(s.getOpcode()==Opcodes.ASTORE && srcOfStore(il,fr,s,dsRef))) all=false; } if(all){ dsRef.add(in); ch=true; } } } }
    Set<AbstractInsnNode> taint = new HashSet<>();
    for (int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); if(in.getOpcode()!=Opcodes.SALOAD) continue; Frame<SourceValue> f=fr[i]; if(f==null) continue; int sz=f.getStackSize();
      for(AbstractInsnNode s:f.getStack(sz-2).insns) if(s.getOpcode()==Opcodes.AALOAD){ Frame<SourceValue> g=fr[il.indexOf(s)]; if(g==null) continue; for(AbstractInsnNode b:g.getStack(g.getStackSize()-2).insns) if(dsRef.contains(b)) taint.add(in); } }
    if (taint.isEmpty() && dsRef.isEmpty()) return out;
    ch=true; while(ch){ ch=false; for(int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); Frame<SourceValue> f=fr[i]; if(f==null||taint.contains(in)) continue; int op=in.getOpcode(); int sz=f.getStackSize(); boolean t=false;
      if (BIN.contains(op)) t = anyT(f.getStack(sz-1),taint)||anyT(f.getStack(sz-2),taint);
      else if (UN.contains(op)) t = anyT(f.getStack(sz-1),taint);
      else if (op==Opcodes.ILOAD){ for(AbstractInsnNode d:f.getLocal(((VarInsnNode)in).var).insns) if(d.getOpcode()==Opcodes.ISTORE){ Frame<SourceValue> g=fr[il.indexOf(d)]; if(g!=null && anyT(g.getStack(g.getStackSize()-1),taint)) t=true; } }
      if (t){ taint.add(in); ch=true; } } }
    for (int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); Frame<SourceValue> f=fr[i]; if(f==null) continue; int op=in.getOpcode(); int sz=f.getStackSize();
      if ((op>=Opcodes.IF_ICMPEQ && op<=Opcodes.IF_ICMPLE) || op==Opcodes.ISUB) { SourceValue x=f.getStack(sz-2), y=f.getStack(sz-1); boolean tx=anyT(x,taint), ty=anyT(y,taint); if(tx==ty) continue;
        List<AbstractInsnNode> cs=new ArrayList<>(); walk(tx? y:x,il,fr,cs,0,new HashSet<>()); for(AbstractInsnNode c:cs) if (CMP.contains(val(c))) out.add(c); }
      else if (op==Opcodes.SASTORE) { boolean isDs=false; for(AbstractInsnNode s2:f.getStack(sz-3).insns) if(s2.getOpcode()==Opcodes.AALOAD){ Frame<SourceValue> g=fr[il.indexOf(s2)]; if(g==null) continue; for(AbstractInsnNode b:g.getStack(g.getStackSize()-2).insns) if(dsRef.contains(b)) isDs=true; }
        if (isDs) { List<AbstractInsnNode> cs=new ArrayList<>(); walk(f.getStack(sz-1),il,fr,cs,0,new HashSet<>()); for(AbstractInsnNode c:cs) if (WR.contains(val(c))) out.add(c); } }
    }
    return out;
  }
  static boolean srcOfStore(InsnList il, Frame<SourceValue>[] fr, AbstractInsnNode st, Set<AbstractInsnNode> ds){ Frame<SourceValue> g=fr[il.indexOf(st)]; if(g==null) return false; SourceValue v=g.getStack(g.getStackSize()-1); if(v.insns.isEmpty()) return false; for(AbstractInsnNode s:v.insns) if(!ds.contains(s)) return false; return true; }
  static boolean anyT(SourceValue v, Set<AbstractInsnNode> t){ for(AbstractInsnNode s:v.insns) if(t.contains(s)) return true; return false; }
  static boolean isConst(AbstractInsnNode s){ int op=s.getOpcode(); return (op>=Opcodes.ICONST_M1&&op<=Opcodes.ICONST_5)||op==Opcodes.BIPUSH||op==Opcodes.SIPUSH||(op==Opcodes.LDC&&((LdcInsnNode)s).cst instanceof Integer); }
  static int val(AbstractInsnNode s){ int op=s.getOpcode(); if (op>=Opcodes.ICONST_M1&&op<=Opcodes.ICONST_5) return op-Opcodes.ICONST_0; if (op==Opcodes.BIPUSH||op==Opcodes.SIPUSH) return ((IntInsnNode)s).operand; return (Integer)((LdcInsnNode)s).cst; }
  static AbstractInsnNode push(int v){ return (v>=-128&&v<=127)? new IntInsnNode(Opcodes.BIPUSH,v) : (v<=32767? new IntInsnNode(Opcodes.SIPUSH,v) : new LdcInsnNode(v)); }
  static void walk(SourceValue v, InsnList il, Frame<SourceValue>[] fr, List<AbstractInsnNode> out, int d, Set<AbstractInsnNode> seen){ if(d>12) return; for(AbstractInsnNode s:v.insns){ if(!seen.add(s)) continue;
    if (isConst(s)) out.add(s); else { Frame<SourceValue> f=fr[il.indexOf(s)]; if(f==null) continue; int sz=f.getStackSize(); int op=s.getOpcode();
      if (BIN.contains(op)) { walk(f.getStack(sz-1),il,fr,out,d+1,seen); walk(f.getStack(sz-2),il,fr,out,d+1,seen); } else if (op==Opcodes.INEG||op==Opcodes.I2B||op==Opcodes.I2S) walk(f.getStack(sz-1),il,fr,out,d+1,seen);
      else if (op==Opcodes.ILOAD){ for(AbstractInsnNode d2: f.getLocal(((VarInsnNode)s).var).insns) if(d2.getOpcode()==Opcodes.ISTORE){ Frame<SourceValue> g=fr[il.indexOf(d2)]; if(g!=null) walk(g.getStack(g.getStackSize()-1),il,fr,out,d+1,seen);} } } } }
}
