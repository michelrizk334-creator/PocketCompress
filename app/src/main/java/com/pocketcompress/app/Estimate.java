package com.pocketcompress.app;

public final class Estimate {
 public static final int[] SHORT_SIDE = {1080, 720, 480};
 private static final int[] VIDEO = {5000000, 2200000, 850000};
 public static final int[] AUDIO = {128000, 96000, 64000};
 public static int bitrate(int preset, long size, long ms, boolean hevc, boolean audio) {
   double input = size * 8000.0 / ms;
   int cap = (int)(VIDEO[preset] * (hevc ? .72 : 1));
   double fraction = new double[]{.75,.48,.25}[preset];
   return Math.max(80000, (int)Math.min(cap, input*fraction-(audio?AUDIO[preset]:0)));
 }
 public static long bytes(long ms, int video, int audio) {
   return (long)Math.ceil(ms * (video + (double)audio) / 8000 * 1.015);
 }
 public static int customBitrate(long ms, double mb, int audio) {
   return (int)Math.max(80000,Math.min(30000000, mb*1000000*8000/(ms*1.025)-audio));
 }
 public static int savings(long input, long output) {
   return (int)Math.round(100.0*(1-output/(double)input));
 }
}
