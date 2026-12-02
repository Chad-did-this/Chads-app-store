package com.chad.pianotranscriber.songs;

public final class Note {
    public final int midi;
    public final double start, end;
    public final boolean left;

    public Note(int midi, double start, double end, boolean left) {
        this.midi=midi; this.start=start; this.end=end; this.left=left;
    }

    public String name() {
        return new String[]{"C","C#","D","D#","E","F","F#","G","G#","A","A#","B"}[midi%12]+(midi/12-2);
    }
}
