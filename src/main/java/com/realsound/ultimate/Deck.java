package com.realsound.ultimate;

import java.util.*;

/** Queue and transport state of one deck. Pure logic. */
public final class Deck {
    public static final int MAX_QUEUE = 100;
    public enum State { STOPPED, PLAYING, PAUSED }
    public List<String> queue = new ArrayList<>();
    public int index = 0, loopsDone = 0;
    public boolean repeat = false, shuffle = false;
    public double pitch = 1.0;
    public transient State state = State.STOPPED;
    public transient long nextAt = 0;

    public boolean add(String track) { if (queue.size() >= MAX_QUEUE) return false; queue.add(track); return true; }
    public String current() { if (queue.isEmpty()) return null; index = Math.floorMod(index, queue.size()); return queue.get(index); }
    public void play() { if (current() != null) { state = State.PLAYING; nextAt = 0; } }
    public void pause() { if (state == State.PLAYING) state = State.PAUSED; }
    public void stop() { state = State.STOPPED; loopsDone = 0; }
    /** Moves by one track. Returns false when the queue ends without repeat. */
    public boolean skip(int dir, Random r) {
        if (queue.isEmpty()) { stop(); return false; }
        loopsDone = 0; nextAt = 0;
        if (shuffle && queue.size() > 1) { int n = r.nextInt(queue.size() - 1); index = n >= index ? n + 1 : n; return true; }
        int n = index + dir;
        if (!repeat && (n < 0 || n >= queue.size())) { index = 0; stop(); return false; }
        index = Math.floorMod(n, queue.size()); return true;
    }
    public void clear() { queue.clear(); index = 0; stop(); }
}
