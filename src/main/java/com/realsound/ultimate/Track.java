package com.realsound.ultimate;

/** A playable track. Bundled tracks are short loops with a separate sub-bass layer. */
public record Track(String id, String title, double seconds, int loops, boolean hasSub) {}
