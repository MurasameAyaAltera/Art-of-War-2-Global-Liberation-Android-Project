import java.io.*; import java.nio.file.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Custom BGM dari folder data (laporan user 2026-12-23, jar s6r -> s6s).
 *
 *  Sebelumnya BGM hanya s0..s9 MIDI di dalam APK: sfx.cnt() menghitung
 *  resource /s0.. berurutan, baris Music ADVANCED SFX (sfx.lv[22]) siklus
 *  mod jumlah itu, a.w() membuka "/s"+a.aj sebagai audio/midi, c memutar
 *  loop 127 kali. Pilihan disimpan nibble bawah byte21 RMS aow2sfx.
 *
 *  Sekarang berkas .mid/.midi/.mp3 di Android/data/<paket>/files/bgm/
 *  ikut tampil sesudah BGM bawaan dengan nama berkasnya (host BgmFolder,
 *  jembatan jar bgm.class dari tools/bgm.java):
 *    sfx.cnt()   badan diganti bgm.cnt() (bawaan + berkas folder)
 *    sfx.lvText  baris 22 -> bgm.label(v)
 *    sfx.op/mu   prolog bgm.refresh() (pindai ulang tiap pengaturan dibuka)
 *    sfx.sv      prolog bgm.persist() (pilihan disimpan menurut nama berkas,
 *                nibble RMS lama tetap ditulis apa adanya)
 *    sfx.ld      sebelum return bgm.resolve() (nama tersimpan dicari lagi,
 *                berkas hilang -> BGM1; mengalahkan clamp indeks RMS lama)
 *    c.<init>    bipush 127 -> iconst_m1 (loop tanpa putus MIDI+MP3)
 *  Berkas folder diserahkan Res.open("/s"+indeks) di host; MP3 dikenali
 *  Manager dari magic-nya. Folder kosong = perilaku lama persis.
 *
 *  Pakai SEKALI di atas s6r:
 *    javac -cp <host+jar> -d work-bgm/classes tools/bgm.java   (versi class 51)
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/BgmFolderPatch.java masuk.jar keluar.jar work-bgm/classes/bgm.class
 *  Gagal keras bila situs tidak persis (termasuk sudah dipatch / bgm.class ada).
 *  Hanya sfx.class + c.class berubah, bgm.class baru. */
public class BgmFolderPatch {
  static MethodNode method(ClassNode c, String name, String desc) {
    for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
    throw new IllegalStateException(c.name + "." + name + desc + " tidak ada");
  }
  static byte[] write(ClassNode c) {
    ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
      protected String getCommonSuperClass(String a, String b) { return "java/lang/Object"; }
    };
    c.accept(w); return w.toByteArray();
  }
  static void prolog(MethodNode m, String call) {
    InsnList p = new InsnList();
    p.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "bgm", call, "()V", false));
    m.instructions.insert(p);
  }
  static int sites;

  static byte[] patchSfx(byte[] b) {
    ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
    // cnt(): badan diganti delegasi
    MethodNode cnt = method(c, "cnt", "()I");
    cnt.instructions.clear(); cnt.tryCatchBlocks.clear(); cnt.localVariables = null;
    InsnList body = new InsnList();
    body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "bgm", "cnt", "()I", false));
    body.add(new InsnNode(Opcodes.IRETURN));
    cnt.instructions.add(body); sites++;
    // lvText(22, v) -> bgm.label(v)
    MethodNode lv = method(c, "lvText", "(II)Ljava/lang/String;");
    InsnList p = new InsnList(); LabelNode orig = new LabelNode();
    p.add(new VarInsnNode(Opcodes.ILOAD, 0));
    p.add(new IntInsnNode(Opcodes.BIPUSH, 22));
    p.add(new JumpInsnNode(Opcodes.IF_ICMPNE, orig));
    p.add(new VarInsnNode(Opcodes.ILOAD, 1));
    p.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "bgm", "label", "(I)Ljava/lang/String;", false));
    p.add(new InsnNode(Opcodes.ARETURN));
    p.add(orig);
    lv.instructions.insert(p); sites++;
    // op()/mu(): pindai ulang folder
    prolog(method(c, "op", "()V"), "refresh"); sites++;
    prolog(method(c, "mu", "()V"), "refresh"); sites++;
    // sv(): simpan pilihan menurut nama
    prolog(method(c, "sv", "()V"), "persist"); sites++;
    // ld(): resolve sebelum return terakhir
    MethodNode ld = method(c, "ld", "()V");
    AbstractInsnNode last = null;
    for (AbstractInsnNode i : ld.instructions.toArray())
      if (i.getOpcode() == Opcodes.RETURN) last = i;
    if (last == null) throw new IllegalStateException("sfx.ld tanpa return");
    ld.instructions.insertBefore(last,
        new MethodInsnNode(Opcodes.INVOKESTATIC, "bgm", "resolve", "()V", false));
    sites++;
    return write(c);
  }

  static byte[] patchC(byte[] b) {
    ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
    MethodNode init = method(c, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V");
    int k = 0;
    for (AbstractInsnNode i : init.instructions.toArray())
      if (i.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) i).operand == 127) {
        init.instructions.set(i, new InsnNode(Opcodes.ICONST_M1)); k++;
      }
    if (k != 1) throw new IllegalStateException("c.<init> bipush127=" + k + " (harapan 1)");
    sites += k;
    return write(c);
  }

  public static void main(String[] a) throws Exception {
    if (a.length != 3) { System.err.println("pakai: BgmFolderPatch masuk.jar keluar.jar bgm.class"); System.exit(2); }
    byte[] bgmClass = Files.readAllBytes(Paths.get(a[2]));
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream();
    boolean sfxSeen = false, cSeen = false;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes(); String n = en.getName();
        if (n.equals("bgm.class")) throw new IllegalStateException("bgm.class sudah ada (sudah dipatch?)");
        if (n.equals("sfx.class")) { b = patchSfx(b); sfxSeen = true; }
        if (n.equals("c.class")) { b = patchC(b); cSeen = true; }
        JarEntry e2 = new JarEntry(n); e2.setTime(en.getTime());
        out.putNextEntry(e2); out.write(b); out.closeEntry();
      }
      JarEntry e2 = new JarEntry("bgm.class");
      out.putNextEntry(e2); out.write(bgmClass); out.closeEntry();
    }
    if (!sfxSeen || !cSeen || sites != 7)
      throw new IllegalStateException("situs=" + sites + " sfx=" + sfxSeen + " c=" + cSeen + " (harapan 7/true/true)");
    Files.write(Paths.get(a[1]), bos.toByteArray());
    System.out.println("ok: 7 situs (sfx cnt/lvText/op/mu/sv/ld + c loop), bgm.class baru");
  }
}
