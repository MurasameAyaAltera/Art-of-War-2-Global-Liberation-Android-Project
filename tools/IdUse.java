import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*; import jdk.internal.org.objectweb.asm.tree.analysis.*;
/** Analisis aliran id unit/bangunan: di mana id dipotong/disimpan sebagai byte. */
public class IdUse implements Opcodes {
  static final class V implements Value {
    Set<String> o=Set.of(), ro=Set.of(); final int size; final boolean t; final String src; final Integer k; final int base;
    V(int size, boolean t, String src, Integer k, int base){this.size=size;this.t=t;this.src=src;this.k=k;this.base=base;}
    public int getSize(){return size;}
    public boolean equals(Object o){ return o instanceof V v && v.size==size && v.t==t && Objects.equals(v.src,src) && Objects.equals(v.k,k) && v.base==base; }
    public int hashCode(){return Objects.hash(size,t,src,k,base);}
  }
  static Map<String,Set<String>> orig=new TreeMap<>(); static TreeMap<String,TreeSet<String>> used=new TreeMap<>();
  static V w(V v,Set<String>... s){ Set<String> n=new TreeSet<>(); for(var x:s) n.addAll(x); V r=new V(v.size,v.t,v.src,v.k,v.base); r.o=n; return r; }
  static void flow(String k,V v){ if(!v.o.isEmpty()&&orig.computeIfAbsent(k,z->new TreeSet<>()).addAll(v.o)) changed=true; }
  static Set<String> og(String k){ return orig.getOrDefault(k,Set.of()); }
  static Map<String,String> alias=new HashMap<>(); static Set<String> tainted=new TreeSet<>(); static TreeSet<String> sinks=new TreeSet<>(); static boolean changed;
  static String find(String f){ while(alias.containsKey(f)) f=alias.get(f); return f; }
  static void union(String a,String b){ a=find(a); b=find(b); if(!a.equals(b)){ alias.put(a,b); if(tainted.contains(a)) tainted.add(b); changed=true; } }
  static void taint(String k){ if(tainted.add(k)) changed=true; }
  static boolean isT(String k){ return tainted.contains(k); }
  static Map<String,ClassNode> cls=new TreeMap<>();
  static String mkey(String owner,String name,String desc){ for(String c=owner;c!=null&&cls.containsKey(c);c=cls.get(c).superName) for(MethodNode m:cls.get(c).methods) if(m.name.equals(name)&&m.desc.equals(desc)) return c+"."+name+desc; return owner+"."+name+desc; }
  static class I extends Interpreter<V> {
    String where; MethodNode mn; String mk;
    I(){super(ASM9);}
    V mk(Type t){ if(t==Type.VOID_TYPE) return null; return new V(t==null?1:t.getSize(),false,null,null,-1); }
    public V newValue(Type t){ return mk(t); }
    public V newParameterValue(boolean inst,int local,Type t){ return w(new V(t.getSize(), isT(mk+"/L"+local), null,null,-1), og(mk+"/L"+local)); }
    void sink(AbstractInsnNode in,String m){ int ln=mn.instructions.indexOf(in); sinks.add(where+" #"+ln+" "+m); }
    public V newOperation(AbstractInsnNode in){
      int op=in.getOpcode();
      if(op>=ICONST_M1&&op<=ICONST_5) return new V(1,false,null,op-ICONST_0,-1);
      if(op==BIPUSH||op==SIPUSH) return new V(1,false,null,((IntInsnNode)in).operand,-1);
      if(op==LDC){ Object c=((LdcInsnNode)in).cst; if(c instanceof Integer n) return new V(1,false,null,n,-1); return new V(c instanceof Long||c instanceof Double?2:1,false,null,null,-1); }
      if(op==GETSTATIC){ FieldInsnNode f=(FieldInsnNode)in; return field(f); }
      return new V(op==LCONST_0||op==LCONST_1||op==DCONST_0||op==DCONST_1?2:1,false,null,null,-1);
    }
    V field(FieldInsnNode f){ Type t=Type.getType(f.desc); String k=f.owner+"."+f.name;
      if(t.getSort()==Type.ARRAY) return new V(1,false,k,null,-1);
      return w(new V(t.getSize(), isT(find(k)), null,null,-1), og(k)); }
    public V copyOperation(AbstractInsnNode in,V v){ return v; }
    public V unaryOperation(AbstractInsnNode in,V v){
      switch(in.getOpcode()){
        case I2B: if(v.t) sink(in,"I2B (id dipotong jadi byte)"); return w(new V(1,v.t,null,null,-1),v.o);
        case I2S: case INEG: case I2C: return w(new V(1,v.t,null,null,-1),v.o);
        case IINC: return new V(1,v.t,null,null,-1);
        case GETFIELD: return field((FieldInsnNode)in);
        case PUTSTATIC: put((FieldInsnNode)in,v); return null;
        case CHECKCAST: return v;
        case IRETURN: return null;
        default: { int op=in.getOpcode(); int s= (op==I2L||op==I2D||op==F2L||op==F2D||op==L2D||op==D2L||op==LNEG||op==DNEG)?2:1; return new V(s,false,null,null,-1); }
      }
    }
    void put(FieldInsnNode f,V v){ Type t=Type.getType(f.desc); String k=f.owner+"."+f.name;
      if(t.getSort()==Type.ARRAY){ if(v.src!=null&&!v.src.startsWith("#")&&!v.src.equals(k)) union(k,v.src); }
      else { flow(k,v); } if(t.getSort()!=Type.ARRAY&&v.t){ taint(find(k)); if(t==Type.BYTE_TYPE) sink(f,"PUT byte "+k); } }
    public V binaryOperation(AbstractInsnNode in,V a,V b){
      int op=in.getOpcode();
      if(op==PUTFIELD){ put((FieldInsnNode)in,b); return null; }
      if(op==BALOAD&&a.src!=null&&find(a.src).equals("a.el")) for(String c:b.ro) used.computeIfAbsent(c,z->new TreeSet<>()).add(where);
      if(op==BALOAD||op==SALOAD||op==IALOAD||op==AALOAD||op==CALOAD){
        String s=a.src==null?null:find(a.src);
        if(op==AALOAD) return new V(1,false,a.src,null,-1);
        boolean t=false; if(s!=null){ if(s.endsWith(".eu")||s.endsWith(".el")||s.endsWith(".F")&&s.startsWith("h")) t=b.base>=0&&isT(s+"#"+b.base); else t=isT(s); }
        V r=new V(1,t,null,null,-1); if(s!=null&&(s.endsWith(".eu")||s.endsWith(".el")||s.equals("h.F"))&&b.base>=0) return w(r,Set.of("kolom "+b.base)); return w(r,s==null?Set.of():og(s));
      }
      if(op==IADD||op==ISUB){ int base=a.k!=null&&a.k>=201?a.k/201:b.k!=null&&b.k>=201?b.k/201:Math.max(a.base,b.base);
        boolean t=a.t||b.t; boolean ak=a.k!=null&&a.k>=201, bk=b.k!=null&&b.k>=201;
        V other = ak?b:bk?a:a.base>=0?b:b.base>=0?a:null;
        if(ak||bk) t=false; V r=new V(1,t,null,null,base);
        if(other!=null){ r.ro = (ak||bk)? other.o : other.ro; return r; }
        return w(r,a.o,b.o); }
      if(op==IMUL){ boolean t=a.t||b.t||(a.k!=null&&a.k==50)||(b.k!=null&&b.k==50); return new V(1,t,null,null,-1); }
      if(op==IAND) return w(new V(1,(a.t&&b.k!=null&&b.k>=255)||(b.t&&a.k!=null&&a.k>=255),null,null,-1), (b.k!=null&&b.k>=127)?a.o:Set.of());
      int s=(op==LADD||op==LSUB||op==LMUL||op==LDIV||op==LREM||op==LAND||op==LOR||op==LXOR||op==LSHL||op==LSHR||op==LUSHR||op==DADD||op==DSUB||op==DMUL||op==DDIV||op==DREM||op==LALOAD||op==DALOAD)?2:1;
      return new V(s,false,null,null,-1);
    }
    public V ternaryOperation(AbstractInsnNode in,V a,V i,V v){ if(a.src!=null&&find(a.src).equals("a.el")) for(String c:i.ro) used.computeIfAbsent(c,z->new TreeSet<>()).add(mn.name+mn.desc);
      if(a.src!=null){ String q=find(a.src); if(!(q.endsWith(".eu")||q.endsWith(".el")||q.equals("h.F"))) flow(q,v); }
      if(v.t&&a.src!=null){ String s=find(a.src); int op=in.getOpcode();
        if(s.endsWith(".eu")||s.endsWith(".el")||(s.equals("h.F"))){ taint(s+"#"+i.base); if(op==BASTORE) sink(in,"BASTORE "+s+" kolom "+i.base); }
        else { taint(s); if(op==BASTORE) sink(in,"BASTORE "+s); } }
      else if(v.t&&in.getOpcode()==BASTORE) sink(in,"BASTORE array-lokal");
      return null; }
    public V naryOperation(AbstractInsnNode in,List<? extends V> vs){
      if(in instanceof MethodInsnNode m){
        String k=mkey(m.owner,m.name,m.desc); Type[] at=Type.getArgumentTypes(m.desc); int local=0,j=0;
        if(m.getOpcode()!=INVOKESTATIC){ local=1; j=1; }
        for(Type t:at){ V v=vs.get(j++); flow(k+"/L"+local,v); if(v.t){ taint(k+"/L"+local); if(t==Type.BYTE_TYPE) sink(in,"arg byte -> "+k); }
          if(v.src!=null&&t.getSort()==Type.ARRAY) sink(in,"ARRAY lolos "+find(v.src)+" -> "+k); local+=t.getSize(); }
        Type r=Type.getReturnType(m.desc); if(r==Type.VOID_TYPE) return null; return w(new V(r.getSize(), isT(k+"/R"),null,null,-1), og(k+"/R"));
      }
      if(in.getOpcode()==INVOKEDYNAMIC) return new V(1,false,null,null,-1);
      return new V(1,false,null,null,-1);
    }
    public void returnOperation(AbstractInsnNode in,V v,V e){ if(v!=null) flow(mk+"/R",v); if(v!=null&&v.t){ taint(mk+"/R"); if(Type.getReturnType(mn.desc)==Type.BYTE_TYPE) sink(in,"return byte"); } }
    public V merge(V a,V b){ if(a.equals(b)&&a.o.equals(b.o)) return a; return w(new V(Math.min(a.size,b.size), a.t||b.t, Objects.equals(a.src,b.src)?a.src:(a.src==null?b.src:a.src), Objects.equals(a.k,b.k)?a.k:null, Math.max(a.base,b.base)),a.o,b.o); }
  }
  public static void main(String[] args) throws Exception {
    var z=new ZipFile(args[0]);
    for(var e:Collections.list(z.entries())){ if(!e.getName().endsWith(".class")) continue; ClassNode c=new ClassNode(); new ClassReader(z.getInputStream(e)).accept(c,0); cls.put(c.name,c); }
    for(int i=1;i<args.length;i++) taint(args[i]);
    for(int round=0;round<30;round++){ changed=false; sinks.clear();
      for(ClassNode c:cls.values()) for(MethodNode m:c.methods){ if(m.instructions.size()==0) continue; I in=new I(); in.mn=m; in.mk=c.name+"."+m.name+m.desc; in.where=in.mk;
        try{ new Analyzer<V>(in).analyze(c.name,m); }catch(Exception ex){ System.out.println("GAGAL "+in.mk+" "+ex); } }
      System.err.println("round "+round+" tainted="+tainted.size()); if(!changed) break; }
    System.out.println("== kolom dipakai sebagai id baris"); used.forEach((k,v)->System.out.println(k+" <- "+v)); System.out.println("== alias"); for(var k:alias.keySet()) System.out.println(k+" = "+find(k));
    System.out.println("== tainted non-param"); for(String t:tainted) if(!t.contains("/L")) System.out.println(t);
    System.out.println("== sinks"); sinks.forEach(System.out::println);
  }
}
