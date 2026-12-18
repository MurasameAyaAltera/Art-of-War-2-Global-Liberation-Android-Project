import java.io.*; import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*; import jdk.internal.org.objectweb.asm.tree.analysis.*;
/**
 * BAGIAN 86 Tahap 3: tabel entitas a.el (alias e.eu, h.F) byte[] -> short[], daftar seleksi a.cv (e.ev, h.J) byte[][] -> short[][].
 * Pakai SESUDAH Stride: java (--add-exports asm, asm.tree, asm.tree.analysis) tools/ShortIds.java masuk.jar keluar.jar
 * I2B hanya dibuang di situs id yang terbukti (IDSITES); penulisan lain tetap memotong ke byte seperti asli.
 */
public class ShortIds implements Opcodes {
  static final Set<String> EL=Set.of("a.el","e.eu","h.F","h.eD"), CV=Set.of("a.cv","e.ev","h.J");
  /** "kelas.metode desc #indeks" dari I2B yang memotong id (hasil analisis aliran id). */
  static final Set<String> IDSITES=Set.of("e.O()V#535","e.a(IIII)V#79",
      "h.a(IIZ)V#96","h.a(IIIIII)V#407","h.c(B)V#68","h.l()Z#266",
      // audit 2026-12-18: id bangunan/tim/unit yang dipotong ke byte (nilai <= 127 tidak berubah, jadi aman)
      "e.B()Z#112","e.B()Z#181","e.y()V#29","e.a(BIIIIZ)Z#18","e.a(BIIIIZ)Z#313","e.a(BIIIIZ)Z#463",
      "h.a(BIIII)I#26","h.a(BIIII)I#337","h.a(IIIIII)V#263","h.a(IIIIII)V#374","h.s()V#583","h.s()V#613","h.w()V#133");
  /** Metode ber-parameter id bertipe byte: deskriptor B -> S (kunci = kelas.metode+desc, nilai = nomor slot lokal). */
  static final Map<String,Integer> IDPARAMS=Map.of("h.a(BI)V",1,"h.a(BII)V",1);
  static final class V implements Value {
    final BasicValue b; final String tag;
    V(BasicValue b,String tag){this.b=b;this.tag=tag;}
    public int getSize(){return b.getSize();}
    public boolean equals(Object o){return o instanceof V v&&v.b.equals(b)&&Objects.equals(v.tag,tag);}
    public int hashCode(){return Objects.hash(b,tag);}
  }
  static final Map<String,String> params=new TreeMap<>();   // "kelas.metode desc/L<n>" -> EL
  static final Map<String,ClassNode> cls=new LinkedHashMap<>();
  static boolean changed;
  static final class I extends Interpreter<V> {
    final BasicInterpreter bi=new BasicInterpreter(); final String mk;
    I(String mk){super(ASM9);this.mk=mk;}
    static V w(BasicValue b){return b==null?null:new V(b,null);}
    public V newValue(Type t){return w(bi.newValue(t));}
    public V newParameterValue(boolean inst,int local,Type t){return new V(bi.newValue(t),params.get(mk+"/L"+local));}
    public V newOperation(AbstractInsnNode in)throws AnalyzerException{
      if(in.getOpcode()==GETSTATIC) return f((FieldInsnNode)in,bi.newOperation(in));
      return w(bi.newOperation(in));}
    static V f(FieldInsnNode f,BasicValue b){String k=f.owner+"."+f.name; return new V(b,EL.contains(k)?"EL":CV.contains(k)?"CVO":null);}
    public V copyOperation(AbstractInsnNode in,V v){return v;}
    public V unaryOperation(AbstractInsnNode in,V v)throws AnalyzerException{
      BasicValue r=bi.unaryOperation(in,v.b);
      if(in.getOpcode()==GETFIELD) return f((FieldInsnNode)in,r);
      if(in.getOpcode()==CHECKCAST) return v;
      return w(r);}
    public V binaryOperation(AbstractInsnNode in,V a,V b)throws AnalyzerException{
      BasicValue r=bi.binaryOperation(in,a.b,b.b);
      if(in.getOpcode()==AALOAD&&"CVO".equals(a.tag)) return new V(r,"CVR");
      return w(r);}
    public V ternaryOperation(AbstractInsnNode in,V a,V b,V c)throws AnalyzerException{bi.ternaryOperation(in,a.b,b.b,c.b);return null;}
    public V naryOperation(AbstractInsnNode in,List<? extends V> vs)throws AnalyzerException{
      List<BasicValue> bs=new ArrayList<>(); for(V v:vs)bs.add(v.b); return w(bi.naryOperation(in,bs));}
    public void returnOperation(AbstractInsnNode in,V v,V e){}
    public V merge(V a,V b){ if(a.equals(b))return a; String t=a.tag!=null?a.tag:b.tag;
      if(a.tag!=null&&b.tag!=null&&!a.tag.equals(b.tag)) throw new IllegalStateException("tag bentrok di "+mk);
      V m=new V(bi.merge(a.b,b.b),t); return m.equals(a)?a:m; }
  }
  static void fail(String s){throw new IllegalStateException(s);}
  public static void main(String[] args)throws Exception{
    ZipFile z=new ZipFile(args[0]);
    for(ZipEntry e:Collections.list(z.entries())) if(e.getName().endsWith(".class")&&!e.getName().startsWith("crk/")){
      ClassNode c=new ClassNode(); new ClassReader(z.getInputStream(e)).accept(c,0); cls.put(e.getName(),c);}
    // 1) sebarkan tag ke parameter (tabel dioper ke sted / zs / penyimpan save)
    Set<String> saveHelpers=Set.of("e.a([Z[B[S[IIIII)V","e.b([Z[B[S[IIIII)V");
    Map<MethodNode,Frame<V>[]> frames=new HashMap<>();
    do{ changed=false;
      for(ClassNode c:cls.values()) for(MethodNode m:c.methods){ if(m.instructions.size()==0)continue;
        String mk=c.name+"."+m.name+m.desc;
        Frame<V>[] fr=new Analyzer<V>(new I(mk)).analyze(c.name,m); frames.put(m,fr);
        for(int i=0;i<fr.length;i++){ if(fr[i]==null||!(m.instructions.get(i) instanceof MethodInsnNode mi))continue;
          Type[] at=Type.getArgumentTypes(mi.desc); int local=mi.getOpcode()==INVOKESTATIC?0:1, top=fr[i].getStackSize()-at.length;
          String callee=mi.owner+"."+mi.name+mi.desc;
          for(int k=0;k<at.length;k++){ String tag=fr[i].getStack(top+k).tag;
            if(tag!=null&&!saveHelpers.contains(callee)){ if(!tag.equals("EL")||!cls.containsKey(mi.owner+".class")) fail("array lolos "+tag+" "+mk+" -> "+callee);
              if(!tag.equals(params.put(callee+"/L"+local,tag))) changed=true; }
            local+=at[k].getSize(); } } }
    }while(changed);
    // desc baru untuk metode yang menerima tabel
    Map<String,String> newDesc=new HashMap<>();
    for(ClassNode c:cls.values()) for(MethodNode m:c.methods){ Type[] at=Type.getArgumentTypes(m.desc); int local=(m.access&ACC_STATIC)!=0?0:1; boolean ch=false;
      for(int k=0;k<at.length;k++){ int s=at[k].getSize(); if("EL".equals(params.get(c.name+"."+m.name+m.desc+"/L"+local))){at[k]=Type.getType("[S");ch=true;} local+=s; }
      Integer ip=IDPARAMS.get(c.name+"."+m.name+m.desc);
      if(ip!=null){ int l2=(m.access&ACC_STATIC)!=0?0:1; Type[] a2=Type.getArgumentTypes(m.desc); for(int k=0;k<a2.length;k++){ if(l2==ip&&a2[k]==Type.BYTE_TYPE){a2[k]=Type.SHORT_TYPE;ch=true;} l2+=a2[k].getSize(); } at=a2.length==at.length&&ch&&!newDescHas(at,a2)?mergeAt(at,a2):at; }
      if(ch) newDesc.put(c.name+"."+m.name+m.desc,Type.getMethodDescriptor(Type.getReturnType(m.desc),at)); }
    // 2) tulis ulang
    int nLd=0,nSt=0,nI2B=0,nSave=0,nAlloc=0; Set<String> found=new HashSet<>();
    for(ClassNode c:cls.values()){
      for(FieldNode f:c.fields){ String k=c.name+"."+f.name; if(EL.contains(k))f.desc="[S"; if(CV.contains(k))f.desc="[[S"; }
      for(MethodNode m:c.methods){ if(m.instructions.size()==0)continue; String mk=c.name+"."+m.name+m.desc;
        Frame<V>[] fr=frames.get(m); AbstractInsnNode[] ins=m.instructions.toArray();
        for(int i=0;i<ins.length;i++){ AbstractInsnNode in=ins[i]; Frame<V> f=fr[i]; int op=in.getOpcode();
          if(in instanceof FieldInsnNode fi){ String k=fi.owner+"."+fi.name;
            if(EL.contains(k)||CV.contains(k)){ fi.desc=EL.contains(k)?"[S":"[[S";
              if(op==PUTFIELD){ AbstractInsnNode p=in.getPrevious(); while(p.getOpcode()<0)p=p.getPrevious();
                if(p instanceof IntInsnNode n&&p.getOpcode()==NEWARRAY&&n.operand==T_BYTE){n.operand=T_SHORT;nAlloc++;}
                else if(p instanceof MultiANewArrayInsnNode mm&&mm.desc.equals("[[B")){mm.desc="[[S";nAlloc++;} } } }
          if(f==null)continue;
          int sz=f.getStackSize();
          if(op==BALOAD&&tag(f.getStack(sz-2))){ m.instructions.set(in,new InsnNode(SALOAD)); nLd++; }
          if(op==BASTORE&&tag(f.getStack(sz-3))){ m.instructions.set(in,new InsnNode(SASTORE)); nSt++; }
          if(op==I2B&&IDSITES.contains(mk+"#"+i)){ found.add(mk+"#"+i); ctx(mk,ins,i); m.instructions.remove(in); nI2B++; }
          if(in instanceof MethodInsnNode mi){ String callee=mi.owner+"."+mi.name+mi.desc;
            if(saveHelpers.contains(callee)){
              // argumen: [Z, [B, [S, ... ; baris/tabel yang kini short[] dipindah dari slot [B ke slot [S
              int top=sz-Type.getArgumentTypes(mi.desc).length;
              if(f.getStack(top+1).tag!=null){
                AbstractInsnNode p=in; int guard=0;
                // cari instruksi sesudah argumen [S terdorong: stack saat itu = top+3
                for(int j=i-1;j>=0;j--){ if(fr[j]!=null&&ins[j].getOpcode()==ACONST_NULL&&fr[j].getStackSize()==top+2){ p=ins[j]; break; } }
                if(p==in) fail("slot [S tidak ketemu "+mk);
                m.instructions.insert(p,new InsnNode(SWAP)); nSave++; } }
            if(newDesc.containsKey(callee)) mi.desc=newDesc.get(callee); } }
      }
      for(MethodNode m:c.methods){ String k=c.name+"."+m.name+m.desc; if(newDesc.containsKey(k)) m.desc=newDesc.get(k); }
    }
    if(!found.equals(IDSITES)){ Set<String> miss=new TreeSet<>(IDSITES); miss.removeAll(found); fail("situs id tidak ketemu: "+miss); }
    ZipOutputStream out=new ZipOutputStream(new FileOutputStream(args[1]));
    for(ZipEntry e:Collections.list(z.entries())){ byte[] data;
      ClassNode c=cls.get(e.getName());
      if(c!=null){ ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_FRAMES){ protected String getCommonSuperClass(String a,String b){return "java/lang/Object";} }; c.accept(w); data=w.toByteArray(); }
      else data=z.getInputStream(e).readAllBytes();
      out.putNextEntry(new ZipEntry(e.getName())); out.write(data); out.closeEntry(); }
    out.close();
    System.out.println("param: "+params.keySet());
    System.out.println("SALOAD="+nLd+" SASTORE="+nSt+" I2B dibuang="+nI2B+" save dipindah="+nSave+" alokasi="+nAlloc);
  }
  static boolean newDescHas(Type[] a,Type[] b){return false;}
  /** gabung: ambil S dari b di posisi yang b-nya S, selain itu dari a. */
  static Type[] mergeAt(Type[] a,Type[] b){Type[] r=a.clone();for(int i=0;i<r.length;i++)if(b[i]==Type.SHORT_TYPE)r[i]=b[i];return r;}
  static boolean tag(V v){return "EL".equals(v.tag)||"CVR".equals(v.tag);}
  /** Cetak konteks situs I2B yang dibuang, untuk diperiksa. Nomor situs = indeks InsnList (termasuk label). */
  static void ctx(String mk,AbstractInsnNode[] ins,int i){ StringBuilder s=new StringBuilder("ID "+mk+"#"+i+":"); int n=0,j=i; while(j>0&&n<9){j--; if(ins[j].getOpcode()>=0)n++;} n=0; for(;j<ins.length&&n<13;j++){ AbstractInsnNode x=ins[j]; int o=x.getOpcode(); if(o<0)continue; n++; s.append(' ').append(j==i?"[I2B]":x instanceof FieldInsnNode f?f.name:x instanceof IntInsnNode v?""+v.operand:x instanceof VarInsnNode v?"v"+v.var:x instanceof MethodInsnNode mm?mm.name+"()":o==SALOAD?"saload":o==SASTORE?"sastore":o==IADD?"+":o==IMUL?"*":o==INEG?"neg":o==DUP2?"dup2":o>=ICONST_0&&o<=ICONST_5?""+(o-ICONST_0):x instanceof JumpInsnNode?"jmp":"op"+o); } System.out.println(s); }
}
