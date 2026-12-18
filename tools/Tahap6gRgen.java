import jdk.internal.org.objectweb.asm.*;
import jdk.internal.org.objectweb.asm.tree.*;
import java.io.*; import java.nio.file.*; import java.util.*; import java.util.zip.*;

/** Tahap 6g: batas 50 di aowtool.RandomGen (buildings, fixPower) dan AowMap.checkBuilding -> 100. Pakai: java $X Tahap6gRgen.java in.jar out.jar */
public class Tahap6gRgen {
    static ClassNode node(byte[] b){ ClassNode n=new ClassNode(); new ClassReader(b).accept(n,0); return n; }
    static byte[] out(ClassNode n){ ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS); n.accept(w); return w.toByteArray(); }
    static int pv(AbstractInsnNode i){ if(i instanceof IntInsnNode && (i.getOpcode()==Opcodes.BIPUSH||i.getOpcode()==Opcodes.SIPUSH)) return ((IntInsnNode)i).operand; return Integer.MIN_VALUE; }
    static AbstractInsnNode nx(AbstractInsnNode i){ do i=i.getNext(); while(i!=null && i.getOpcode()<0); return i; }
    public static void main(String[] a) throws Exception {
        Map<String,byte[]> ent = new LinkedHashMap<>();
        try (ZipFile z = new ZipFile(a[0])) { for (Enumeration<? extends ZipEntry> e=z.entries(); e.hasMoreElements();) { ZipEntry x=e.nextElement(); ent.put(x.getName(), z.getInputStream(x).readAllBytes()); } }
        int sites=0;
        // RandomGen: "50 - m.countOwner(side)" di buildings() dan fixPower()
        ClassNode rg = node(ent.get("aowtool/RandomGen.class"));
        int rgSites=0;
        for (MethodNode m : rg.methods) if (m.name.equals("buildings") || m.name.equals("fixPower"))
            for (AbstractInsnNode i=m.instructions.getFirst(); i!=null; i=i.getNext()) if (pv(i)==50) {
                AbstractInsnNode n1=nx(i), n2=n1==null?null:nx(n1), n3=n2==null?null:nx(n2);
                if (n1!=null && n1.getOpcode()==Opcodes.ALOAD && n2 instanceof FieldInsnNode && ((FieldInsnNode)n2).name.equals("m")
                    && n3!=null) {
                    // pastikan ada countOwner beberapa instruksi sesudahnya lalu ISUB
                    AbstractInsnNode k=n3; boolean co=false; for(int t=0;t<3&&k!=null;t++){ if(k instanceof MethodInsnNode && ((MethodInsnNode)k).name.equals("countOwner")) {co=true;break;} k=nx(k);} 
                    AbstractInsnNode sub = co? nx(k):null;
                    if (co && sub!=null && sub.getOpcode()==Opcodes.ISUB) { ((IntInsnNode)i).operand=100; rgSites++; }
                }
            }
        for (MethodNode m : rg.methods) for (AbstractInsnNode i=m.instructions.getFirst(); i!=null; i=i.getNext())
            if (i instanceof LdcInsnNode && "Bangunan: sudah mencapai batas 50 per pihak, tidak ada yang ditambah".equals(((LdcInsnNode)i).cst)) { ((LdcInsnNode)i).cst="Bangunan: sudah mencapai batas 100 per pihak, tidak ada yang ditambah"; rgSites++; }
        System.out.println("RandomGen situs="+rgSites+" (harus 3)"); sites+=rgSites;
        // AowMap.checkBuilding: if (count >= 50) "Batas 50 ..."
        ClassNode am = node(ent.get("aowtool/AowMap.class"));
        int amSites=0;
        for (MethodNode m : am.methods) if (m.name.equals("checkBuilding"))
            for (AbstractInsnNode i=m.instructions.getFirst(); i!=null; i=i.getNext()) {
                if (pv(i)==50) { AbstractInsnNode j=nx(i), l=j==null?null:nx(j); if (j!=null && j.getOpcode()==Opcodes.IF_ICMPLT && l instanceof LdcInsnNode) { ((IntInsnNode)i).operand=100; amSites++; } }
                if (i instanceof LdcInsnNode && "Batas 50 bangunan per pihak tercapai".equals(((LdcInsnNode)i).cst)) { ((LdcInsnNode)i).cst="Batas 100 bangunan per pihak tercapai"; amSites++; }
            }
        System.out.println("AowMap situs="+amSites+" (harus 2)"); sites+=amSites;
        if (rgSites!=3 || amSites!=2) { System.err.println("GAGAL"); System.exit(1); }
        ent.put("aowtool/RandomGen.class", out(rg)); ent.put("aowtool/AowMap.class", out(am));
        try (ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(a[1]))) { for (Map.Entry<String,byte[]> e : ent.entrySet()) { zo.putNextEntry(new ZipEntry(e.getKey())); zo.write(e.getValue()); zo.closeEntry(); } }
        System.out.println("OK situs="+sites);
    }
}
