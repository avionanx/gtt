package org.gtt;

public enum Bpp {
  BPP_4(4),
  BPP_8(8),
  BPP_16(16),
  BPP_24(24);

  public final int val;

  private Bpp(final int val) {
    this.val = val;
  }
}
