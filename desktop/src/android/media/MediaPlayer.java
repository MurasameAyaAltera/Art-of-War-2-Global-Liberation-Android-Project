package android.media;

import java.io.File;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequencer;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;

/** Musik: MIDI lewat Sequencer, selain itu Clip (WAV/AIFF/AU; MP3 tidak didukung Java). */
public class MediaPlayer {
    public interface OnCompletionListener { void onCompletion(MediaPlayer p); }
    private String path;
    private Sequencer seq;
    private Clip clip;
    private boolean looping;
    private OnCompletionListener done;

    public void setDataSource(String p) { path = p; }
    public void prepare() throws Exception {
        byte[] head = new byte[4];
        try (java.io.InputStream in = new java.io.FileInputStream(path)) { in.read(head); }
        if (head[0] == 'M' && head[1] == 'T' && head[2] == 'h' && head[3] == 'd') {
            seq = MidiSystem.getSequencer();
            seq.open();
            seq.setSequence(MidiSystem.getSequence(new File(path)));
            seq.addMetaEventListener(m -> { if (m.getType() == 47 && done != null) done.onCompletion(this); });
        } else {
            clip = AudioSystem.getClip();
            clip.open(AudioSystem.getAudioInputStream(new File(path)));
            clip.addLineListener(e -> {
                if (e.getType() == javax.sound.sampled.LineEvent.Type.STOP && done != null && clip != null
                        && clip.getFramePosition() >= clip.getFrameLength()) done.onCompletion(this);
            });
        }
    }
    public void setLooping(boolean v) { looping = v; if (seq != null) seq.setLoopCount(v ? Sequencer.LOOP_CONTINUOUSLY : 0); }
    public void setOnCompletionListener(OnCompletionListener l) { done = l; }
    public void setVolume(float l, float r) {
        if (clip != null && clip.isControlSupported(javax.sound.sampled.FloatControl.Type.MASTER_GAIN)) {
            javax.sound.sampled.FloatControl g = (javax.sound.sampled.FloatControl) clip.getControl(javax.sound.sampled.FloatControl.Type.MASTER_GAIN);
            g.setValue(Math.max(g.getMinimum(), (float) (20 * Math.log10(Math.max(0.0001f, l)))));
        }
    }
    public void start() {
        if (seq != null) seq.start();
        if (clip != null) { if (looping) clip.loop(Clip.LOOP_CONTINUOUSLY); else clip.start(); }
    }
    public void pause() { if (seq != null && seq.isRunning()) seq.stop(); if (clip != null) clip.stop(); }
    public void stop() { pause(); }
    public void seekTo(int ms) { if (seq != null) seq.setMicrosecondPosition(ms * 1000L); if (clip != null) clip.setMicrosecondPosition(ms * 1000L); }
    public void release() { if (seq != null) seq.close(); if (clip != null) clip.close(); seq = null; clip = null; }
    public int getDuration() { return (int) ((seq != null ? seq.getMicrosecondLength() : clip != null ? clip.getMicrosecondLength() : 0) / 1000); }
    public int getCurrentPosition() { return (int) ((seq != null ? seq.getMicrosecondPosition() : clip != null ? clip.getMicrosecondPosition() : 0) / 1000); }
}
