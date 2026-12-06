package io.github.nexalloy.revanced.instagram;

import com.facebook.rsys.audio.frame.gen.AudioFrame;
import com.facebook.rsys.audio.gen.AudioEncodedPacket;
import com.facebook.rsys.audio.gen.AudioSourceSink;

import java.util.function.Consumer;

/** Loaded with Instagram's class loader as parent. The callback crosses through a platform type. */
public final class CallRecordAudioSink extends AudioSourceSink {
    private final Consumer<Object> onAudioFrame;

    public CallRecordAudioSink(Consumer<Object> onAudioFrame) {
        this.onAudioFrame = onAudioFrame;
    }

    @Override
    public void onFrame(AudioFrame frame) {
        if (frame != null) onAudioFrame.accept(frame);
    }

    @Override
    public void onEncodedPacket(AudioEncodedPacket packet) {
    }

    @Override
    public void onPositionUpdate(float x, float y, float z) {
    }
}
