// Adapted from SysAdminDoc/HushGram (GPL-3.0): compile-time stub of Instagram's
// com.facebook.rsys.audio.gen.AudioSourceSink (rsys call engine audio sink).
// Compiled into the compileOnly :stub module only: at runtime the module classloader
// resolves the host class through HostLibraryClassLoader, so subclasses extend the
// real Instagram class. Signatures verified against Instagram 457.0.0.55.73.
package com.facebook.rsys.audio.gen;

public abstract class AudioSourceSink {
    public AudioSourceSink() {
    }

    public abstract void onFrame(com.facebook.rsys.audio.frame.gen.AudioFrame frame);

    public abstract void onEncodedPacket(com.facebook.rsys.audio.gen.AudioEncodedPacket packet);

    public abstract void onPositionUpdate(float x, float y, float z);
}
