import jdk.internal.org.objectweb.asm.*;
import jdk.internal.org.objectweb.asm.tree.*;
import java.io.*; import java.nio.file.*; import java.util.*; import java.util.zip.*;

/** Tahap 6f: batas Enemy Buildings Random Map 50 -> 100. Pakai: java $X Tahap6fRgen.java in.jar out.jar RCnt.class */
public class Tahap6fRgen {
    static ClassNode node(byte[] b){ ClassNode n=new ClassNode(); new ClassReader(b).accept(n,0); return n; }
    static byte[] out(ClassNode n){ ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS); n.accept(w); return w.toByteArray(); }
    static int pushVal(AbstractInsnNode i){ if(i instanceof IntInsnNode && (i.getOpcode()==Opcodes.BIPUSH||i.getOpcode()==Opcodes.SIPUSH)) return ((IntInsnNode)i).operand; return Integer.MIN_VALUE; }
    static AbstractInsnNode nx(AbstractInsnNode i){ do i=i.getNext(); while(i!=null && i.getOpcode()<0); return i; }

    public static void main(String[] a) throws Exception {
        byte[] rcnt = Files.readAllBytes(Paths.get(a[2]));
        Map<String,byte[]> ent = new LinkedHashMap<>();
        try (ZipFile z = new ZipFile(a[0])) {
            for (Enumeration<? extends ZipEntry> e=z.entries(); e.hasMoreElements();) { ZipEntry x=e.nextElement(); ent.put(x.getName(), z.getInputStream(x).readAllBytes()); }
        }
        int sites=0;
        // 1) RSet.MAX[5]: 50 -> 100
        ClassNode rs = node(ent.get("crk/RSet.class"));
        for (MethodNode m : rs.methods) if (m.name.equals("<clinit>"))
            for (AbstractInsnNode i=m.instructions.getFirst(); i!=null; i=i.getNext()) {
                if (pushVal(i)==50) { AbstractInsnNode n1=nx(i), n2=n1==null?null:nx(n1);
                    if (n1!=null && n1.getOpcode()==Opcodes.IASTORE && n2 instanceof FieldInsnNode && ((FieldInsnNode)n2).name.equals("MAX")) { ((IntInsnNode)i).operand=100; sites++; } }
            }
        // 2) rmn: teks bantuan
        ClassNode rm = node(ent.get("rmn.class"));
        for (MethodNode m : rm.methods) for (AbstractInsnNode i=m.instructions.getFirst(); i!=null; i=i.getNext())
            if (i instanceof LdcInsnNode && "musuh: 1 sampai 50".equals(((LdcInsnNode)i).cst)) { ((LdcInsnNode)i).cst="musuh: 1 sampai 100"; sites++; }
        // 3) RGen.placeBuildings + RGen.layout (ukuran zona ikut jumlah): clamp(area/110,12,46) -> RCnt.cnt(area, wantBuildings)
        ClassNode rg = node(ent.get("crk/RGen.class"));
        for (MethodNode m : rg.methods) if (m.name.equals("placeBuildings") || m.name.equals("layout"))
            for (AbstractInsnNode i=m.instructions.getFirst(); i!=null; i=i.getNext()) {
                if (pushVal(i)==110) {
                    AbstractInsnNode d=nx(i), p12=d==null?null:nx(d), p46=p12==null?null:nx(p12), cl=p46==null?null:nx(p46);
                    if (d!=null&&d.getOpcode()==Opcodes.IDIV && pushVal(p12)==12 && pushVal(p46)==46 && cl instanceof MethodInsnNode && ((MethodInsnNode)cl).name.equals("clamp")) {
                        InsnList r=new InsnList();
                        r.add(new FieldInsnNode(Opcodes.GETSTATIC,"crk/RGen","wantBuildings","I"));
                        r.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"crk/RCnt","cnt","(II)I",false));
                        m.instructions.insertBefore(i,r);
                        for (AbstractInsnNode k : new AbstractInsnNode[]{i,d,p12,p46,cl}) m.instructions.remove(k);
                        sites++; break;
                    }
                }
            }
        if (sites!=4) { System.err.println("GAGAL: situs="+sites+" (harus 4)"); System.exit(1); }
        ent.put("crk/RSet.class", out(rs)); ent.put("rmn.class", out(rm)); ent.put("crk/RGen.class", out(rg)); ent.put("crk/RCnt.class", rcnt);
        try (ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(a[1]))) {
            for (Map.Entry<String,byte[]> e : ent.entrySet()) { zo.putNextEntry(new ZipEntry(e.getKey())); zo.write(e.getValue()); zo.closeEntry(); }
        }
        System.out.println("OK situs="+sites);
    }
}
