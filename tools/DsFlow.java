import java.io.*; import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*; import jdk.internal.org.objectweb.asm.tree.analysis.*;
/** Pemetaan aliran nilai e.dS (hunian petak). Pakai: DsFlow in.jar > hasil.txt
 *  Cetak, tiap konsumsi nilai dS (dibandingkan/dihitung dengan konstanta), konstanta lawannya. */
public class DsFlow {
  static Set<String> DS = Set.of("e.dS","h.w","a.cg");
  static Set<Integer> BIN = Set.of(Opcodes.IADD,Opcodes.ISUB,Opcodes.IMUL,Opcodes.IDIV,Opcodes.IREM,Opcodes.IAND,Opcodes.IOR,Opcodes.IXOR,Opcodes.ISHL,Opcodes.ISHR,Opcodes.IUSHR);
  static Set<Integer> UN = Set.of(Opcodes.INEG,Opcodes.I2B,Opcodes.I2S,Opcodes.DUP);
  public static void main(String[] a) throws Exception {
    ZipFile z = new ZipFile(a[0]);
    for (var en = z.entries(); en.hasMoreElements();) {
      ZipEntry ze = en.nextElement(); if (!ze.getName().endsWith(".class")) continue;
      ClassNode cn = new ClassNode(); new ClassReader(z.getInputStream(ze).readAllBytes()).accept(cn, 0);
      for (MethodNode mn : cn.methods) {
        if (mn.instructions.size()==0) continue;
        Frame<SourceValue>[] fr; try { fr = new Analyzer<>(new SourceInterpreter()).analyze(cn.name, mn); } catch (Exception ex) { continue; }
        InsnList il = mn.instructions; int n = il.size();
        // locals yang menyimpan array dS: ASTORE dari GETFIELD dS
        Set<AbstractInsnNode> dsRef = new HashSet<>(); // producer insn yang menghasilkan array dS ([[S)
        for (int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); if (in instanceof FieldInsnNode fi && in.getOpcode()==Opcodes.GETFIELD && DS.contains(fi.owner+"."+fi.name)) dsRef.add(in); }
        boolean ch=true; while(ch){ ch=false; for(int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); Frame<SourceValue> f=fr[i]; if(f==null) continue;
          if (in.getOpcode()==Opcodes.ALOAD && !dsRef.contains(in)){ SourceValue lv=f.getLocal(((VarInsnNode)in).var); boolean all=!lv.insns.isEmpty(); for(AbstractInsnNode s:lv.insns){ if(!(s.getOpcode()==Opcodes.ASTORE && srcOfStore(il,fr,s,dsRef))) all=false; } if(all){ dsRef.add(in); ch=true; } } } }
        // SALOAD dari baris dS
        Set<AbstractInsnNode> taint = new HashSet<>();
        for (int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); if(in.getOpcode()!=Opcodes.SALOAD) continue; Frame<SourceValue> f=fr[i]; if(f==null) continue; int sz=f.getStackSize();
          SourceValue arr=f.getStack(sz-2); for(AbstractInsnNode s:arr.insns) if(s.getOpcode()==Opcodes.AALOAD){ Frame<SourceValue> g=fr[il.indexOf(s)]; if(g==null) continue; SourceValue base=g.getStack(g.getStackSize()-2); for(AbstractInsnNode b:base.insns) if(dsRef.contains(b)) taint.add(in); } }
        if (taint.isEmpty()) continue;
        ch=true; while(ch){ ch=false; for(int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); Frame<SourceValue> f=fr[i]; if(f==null||taint.contains(in)) continue; int op=in.getOpcode(); int sz=f.getStackSize();
          boolean t=false;
          if (BIN.contains(op)) t = anyT(f.getStack(sz-1),taint)||anyT(f.getStack(sz-2),taint);
          else if (UN.contains(op)) t = anyT(f.getStack(sz-1),taint);
          else if (op==Opcodes.ILOAD){ SourceValue lv=f.getLocal(((VarInsnNode)in).var); t=anyT2(lv,taint,il,fr); }
          if (t){ taint.add(in); ch=true; } } }
        for (int i=0;i<n;i++){ AbstractInsnNode in=il.get(i); Frame<SourceValue> f=fr[i]; if(f==null) continue; int op=in.getOpcode(); int sz=f.getStackSize();
          boolean cmp = op>=Opcodes.IF_ICMPEQ && op<=Opcodes.IF_ICMPLE;
          if (cmp || BIN.contains(op)) { SourceValue x=f.getStack(sz-2), y=f.getStack(sz-1); boolean tx=anyT(x,taint), ty=anyT(y,taint);
            if (tx==ty) { if(tx && cmp) System.out.println(cn.name+"."+mn.name+mn.desc+"#"+i+" "+opn(op)+" dS vs dS"); continue; }
            SourceValue o = tx? y:x; List<Integer> cs=new ArrayList<>(); walk(o,il,fr,cs,0,new HashSet<>());
            // hanya laporkan bila operan taint masih "mentah" atau cmp
            System.out.println(cn.name+"."+mn.name+mn.desc+"#"+i+" "+opn(op)+(tx?" dS,":" ,dS")+" const="+cs); }
          else if (op>=Opcodes.IFEQ && op<=Opcodes.IFLE) { if(anyT(f.getStack(sz-1),taint)) System.out.println(cn.name+"."+mn.name+mn.desc+"#"+i+" "+opn(op)+" dS vs 0"); }
          else if (op==Opcodes.BALOAD||op==Opcodes.SALOAD||op==Opcodes.IALOAD||op==Opcodes.AALOAD) { if(anyT(f.getStack(sz-1),taint)&&!taint.contains(in)) System.out.println(cn.name+"."+mn.name+mn.desc+"#"+i+" "+opn(op)+" index<-dS"); }
          else if (op==Opcodes.SASTORE) { SourceValue arr=f.getStack(sz-3); boolean isDs=false; for(AbstractInsnNode s2:arr.insns) if(s2.getOpcode()==Opcodes.AALOAD){ Frame<SourceValue> g=fr[il.indexOf(s2)]; if(g==null) continue; for(AbstractInsnNode b:g.getStack(g.getStackSize()-2).insns) if(dsRef.contains(b)) isDs=true; }
            if (isDs) { List<Integer> cs=new ArrayList<>(); walk(f.getStack(sz-1),il,fr,cs,0,new HashSet<>()); System.out.println(cn.name+"."+mn.name+mn.desc+"#"+i+" STORE dS const="+cs+(anyT(f.getStack(sz-1),taint)?" (dari dS)":"")); } }
        }
      }
    }
  }
  static boolean srcOfStore(InsnList il, Frame<SourceValue>[] fr, AbstractInsnNode st, Set<AbstractInsnNode> ds){ Frame<SourceValue> g=fr[il.indexOf(st)]; if(g==null) return false; SourceValue v=g.getStack(g.getStackSize()-1); if(v.insns.isEmpty()) return false; for(AbstractInsnNode s:v.insns) if(!ds.contains(s)) return false; return true; }
  static boolean anyT(SourceValue v, Set<AbstractInsnNode> t){ for(AbstractInsnNode s:v.insns) if(t.contains(s)) return true; return false; }
  static boolean anyT2(SourceValue lv, Set<AbstractInsnNode> t, InsnList il, Frame<SourceValue>[] fr){ for(AbstractInsnNode d:lv.insns) if(d.getOpcode()==Opcodes.ISTORE){ Frame<SourceValue> g=fr[il.indexOf(d)]; if(g!=null && anyT(g.getStack(g.getStackSize()-1),t)) return true; } return false; }
  static void walk(SourceValue v, InsnList il, Frame<SourceValue>[] fr, List<Integer> out, int d, Set<AbstractInsnNode> seen){ if(d>12) return; for(AbstractInsnNode s:v.insns){ if(!seen.add(s)) continue; int op=s.getOpcode();
    if (op>=Opcodes.ICONST_M1&&op<=Opcodes.ICONST_5) out.add(op-Opcodes.ICONST_0); else if(op==Opcodes.BIPUSH||op==Opcodes.SIPUSH) out.add(((IntInsnNode)s).operand); else if(op==Opcodes.LDC&&((LdcInsnNode)s).cst instanceof Integer) out.add((Integer)((LdcInsnNode)s).cst);
    else { Frame<SourceValue> f=fr[il.indexOf(s)]; if(f==null) continue; int sz=f.getStackSize();
      if (BIN.contains(op)) { walk(f.getStack(sz-1),il,fr,out,d+1,seen); walk(f.getStack(sz-2),il,fr,out,d+1,seen); } else if (op==Opcodes.INEG||op==Opcodes.I2B||op==Opcodes.I2S) walk(f.getStack(sz-1),il,fr,out,d+1,seen);
      else if (op==Opcodes.ILOAD){ for(AbstractInsnNode d2: f.getLocal(((VarInsnNode)s).var).insns) if(d2.getOpcode()==Opcodes.ISTORE){ Frame<SourceValue> g=fr[il.indexOf(d2)]; if(g!=null) walk(g.getStack(g.getStackSize()-1),il,fr,out,d+1,seen);} } } } }
  static String opn(int op){ String[] n={"IADD","","","","ISUB"}; return switch(op){ case Opcodes.IADD->"IADD"; case Opcodes.ISUB->"ISUB"; case Opcodes.IMUL->"IMUL"; case Opcodes.IDIV->"IDIV"; case Opcodes.IREM->"IREM"; case Opcodes.IAND->"IAND"; case Opcodes.IOR->"IOR"; case Opcodes.IXOR->"IXOR"; case Opcodes.ISHL->"ISHL"; case Opcodes.ISHR->"ISHR"; case Opcodes.IUSHR->"IUSHR"; case Opcodes.IF_ICMPEQ->"IF_ICMPEQ"; case Opcodes.IF_ICMPNE->"IF_ICMPNE"; case Opcodes.IF_ICMPLT->"IF_ICMPLT"; case Opcodes.IF_ICMPGE->"IF_ICMPGE"; case Opcodes.IF_ICMPGT->"IF_ICMPGT"; case Opcodes.IF_ICMPLE->"IF_ICMPLE"; case Opcodes.IFEQ->"IFEQ"; case Opcodes.IFNE->"IFNE"; case Opcodes.IFLT->"IFLT"; case Opcodes.IFGE->"IFGE"; case Opcodes.IFGT->"IFGT"; case Opcodes.IFLE->"IFLE"; case Opcodes.BALOAD->"BALOAD"; case Opcodes.SALOAD->"SALOAD"; case Opcodes.IALOAD->"IALOAD"; case Opcodes.AALOAD->"AALOAD"; default->""+op; }; }
}
