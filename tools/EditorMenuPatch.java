import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Menu CUSTOM GAME > MAP EDITOR (di atas RECORD), jar s6i -> s6j.
 *
 *  Layar menu itu data-driven (tools/EditorMenuRes.py: di=6 jadi [14,128,129,131,130],
 *  s0[131] = "Map Editor"/"Editor Peta"; gambar baris e.dm sudah menangani id >= 128 lewat
 *  id & 0xFF lalu teks s0[id]). Yang memilih aksi BUKAN dispatch native e.E(), melainkan
 *  rmn.newGame(Le;I)Z berdasarkan nomor baris e.bp: 0 SELECT MAP, 1 RANDOM MAP,
 *  2 CUSTOM CAMPAIGN, 3 RECORD. Baris 1..3 selalu return true, jadi id negatif 128..130
 *  tidak pernah sampai ke e.E() (di sana id byte bertanda akan mengindeks SEBELUM blok 83).
 *  Item editor mengikuti aturan yang sama: selalu ditelan rmn.
 *
 *  Perubahan hanya di rmn.newGame:
 *    - satu-satunya ICONST_3 (perbandingan RECORD) -> ICONST_4;
 *    - cabang editor disisipkan sesudah label+frame target tombol 5/10, SEBELUM
 *      "aload_0; getfield e.bp; istore_2":
 *          aload_0; getfield e.bp:I; iconst_3; if_icmpne Lorig
 *          invokestatic Bridge.openEditor()V; iconst_1; ireturn
 *          Lorig: <frame F_SAME>
 *      Di titik itu lokal masih (e,int), jadi frame append-int lama sesudah istore_2 tetap
 *      benar dan COMPUTE_FRAMES tidak perlu (rmn v51 punya StackMapTable; cukup COMPUTE_MAXS
 *      + satu F_SAME manual, kebiasaan patcher repo ini).
 *  Bridge.openEditor() tidak memblokir: host Android menandai guard lalu startActivity
 *  EditorHomeActivity di UI thread; stub simulator hanya mencatat panggilan. State menu
 *  diam (baris tidak terpicu lagi, e.bp tetap 3) sehingga Back dari editor kembali ke
 *  CUSTOM GAME persis seperti ditinggalkan.
 *
 *  Pakai SEKALI di atas s6i:
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/EditorMenuPatch.java masuk.jar keluar.jar
 *  Gagal keras bila bentuk rmn.newGame tidak seperti yang diharapkan atau patch sudah ada. */
public class EditorMenuPatch {
  static AbstractInsnNode nextReal(AbstractInsnNode i) {
    i = i.getNext(); while (i != null && i.getOpcode() < 0) i = i.getNext(); return i;
  }
  static AbstractInsnNode prevReal(AbstractInsnNode i) {
    i = i.getPrevious(); while (i != null && i.getOpcode() < 0) i = i.getPrevious(); return i;
  }
  public static void main(String[] a) throws Exception {
    if (a.length != 2) { System.err.println("pakai: EditorMenuPatch masuk.jar keluar.jar"); System.exit(2); }
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream(); int sites = 0;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("rmn.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          MethodNode ng = null;
          for (MethodNode m : c.methods) {
            for (AbstractInsnNode i : m.instructions)
              if (i instanceof MethodInsnNode && ((MethodInsnNode) i).name.equals("openEditor"))
                throw new IllegalStateException("rmn sudah merujuk openEditor: patch sudah diterapkan");
            if (m.name.equals("newGame") && m.desc.equals("(Le;I)Z")) ng = m;
          }
          if (ng == null) throw new IllegalStateException("rmn.newGame(Le;I)Z tidak ada");
          // (1) perbandingan RECORD: satu-satunya ICONST_3, didahului iload_2, diikuti if_icmpne
          AbstractInsnNode rec = null; int n3 = 0;
          for (AbstractInsnNode i : ng.instructions) if (i.getOpcode() == Opcodes.ICONST_3) { rec = i; n3++; }
          if (n3 != 1) throw new IllegalStateException("ICONST_3 di newGame=" + n3 + " (harap 1)");
          AbstractInsnNode pr = prevReal(rec), nx = nextReal(rec);
          if (pr == null || pr.getOpcode() != Opcodes.ILOAD || ((VarInsnNode) pr).var != 2
              || nx == null || nx.getOpcode() != Opcodes.IF_ICMPNE)
            throw new IllegalStateException("bentuk perbandingan RECORD bukan iload_2; iconst_3; if_icmpne");
          ng.instructions.set(rec, new InsnNode(Opcodes.ICONST_4)); sites++;
          // (2) titik sisip: getfield e.bp pertama, didahului aload_0, diikuti istore_2
          FieldInsnNode bp = null;
          for (AbstractInsnNode i : ng.instructions)
            if (i instanceof FieldInsnNode && ((FieldInsnNode) i).owner.equals("e")
                && ((FieldInsnNode) i).name.equals("bp") && ((FieldInsnNode) i).desc.equals("I")) { bp = (FieldInsnNode) i; break; }
          if (bp == null || bp.getOpcode() != Opcodes.GETFIELD) throw new IllegalStateException("getfield e.bp tidak ada");
          AbstractInsnNode al = bp.getPrevious();
          if (al == null || al.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) al).var != 0)
            throw new IllegalStateException("sebelum getfield e.bp bukan aload_0");
          AbstractInsnNode st = nextReal(bp);
          if (st == null || st.getOpcode() != Opcodes.ISTORE || ((VarInsnNode) st).var != 2)
            throw new IllegalStateException("sesudah getfield e.bp bukan istore_2");
          // label+frame target tombol 5/10 harus persis sebelum aload_0 itu (lokal masih (e,int))
          AbstractInsnNode before = al.getPrevious();
          boolean hasFrame = false, hasLabel = false;
          while (before != null && before.getOpcode() < 0) {
            if (before instanceof FrameNode) hasFrame = true;
            if (before instanceof LabelNode) hasLabel = true;
            before = before.getPrevious();
          }
          if (!hasLabel || !hasFrame) throw new IllegalStateException("label/frame sebelum aload_0 e.bp tidak lengkap");
          LabelNode lorig = new LabelNode();
          InsnList p = new InsnList();
          p.add(new VarInsnNode(Opcodes.ALOAD, 0));
          p.add(new FieldInsnNode(Opcodes.GETFIELD, "e", "bp", "I"));
          p.add(new InsnNode(Opcodes.ICONST_3));
          p.add(new JumpInsnNode(Opcodes.IF_ICMPNE, lorig));
          p.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "javax/microedition/lcdui/Bridge", "openEditor", "()V", false));
          p.add(new InsnNode(Opcodes.ICONST_1));
          p.add(new InsnNode(Opcodes.IRETURN));
          p.add(lorig);
          p.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
          ng.instructions.insertBefore(al, p); sites++;
          ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(cw); b = cw.toByteArray();
        }
        out.putNextEntry(new JarEntry(en.getName())); out.write(b); out.closeEntry();
      }
    }
    if (sites != 2) throw new IllegalStateException("rmn.class tidak ditemukan / situs=" + sites);
    try (FileOutputStream f = new FileOutputStream(a[1])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + sites + " (rmn.newGame: baris 3 MAP EDITOR, RECORD baris 4)");
  }
}
