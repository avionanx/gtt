package org.gtt;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import org.apache.logging.log4j.LogManager;
import org.joml.Vector3i;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import static org.lwjgl.stb.STBImageWrite.stbi_write_bmp;

public class Tim {
  private static final org.apache.logging.log4j.Logger LOGGER = LogManager.getFormatterLogger(Tim.class);

  //HEADERS
  final byte magic = 0x10;
  final byte version = 0x0;
  final short reserved = 0x0;
  int flags = 0x0;
  //CLUT DATA
  short clutSize;
  short clutX;
  short clutY;
  short clutWidth;
  short clutHeight;
  private final ArrayList<Short> palette = new ArrayList<>();
  //PIXEL DATA
  int pixelSize;
  short pixelX;
  short pixelY;
  short pixelWidth;
  short pixelHeight;
  private final ArrayList<Byte> outPixels;

  private final ArrayList<Vector3i> inPixels;
  private final int width;
  private final int height;

  private final Bpp bpp;
  public Tim(final ByteBuffer buffer, final int w, final int h, final Bpp bpp) {
    this.width = w;
    this.height = h;
    this.bpp = bpp;

    this.pixelWidth = (short)(w * bpp.val / 16);
    this.pixelHeight = (short)h;
    this.pixelSize = w * h + 0xc;

    inPixels = new ArrayList<>(width *  height);
    outPixels = new ArrayList<>(Collections.nCopies(width * height, (byte)0));
    while (buffer.remaining() >= 3) {
      final int r = Byte.toUnsignedInt(buffer.get());
      final int g = Byte.toUnsignedInt(buffer.get());
      final int b = Byte.toUnsignedInt(buffer.get());

      inPixels.add(new Vector3i(r, g, b));
    }

    switch (this.bpp) {
      case BPP_4 -> {
        flags |= 0b00001000;
        clutWidth = 16;
        clutHeight = 1;
        clutX = 0;
        clutY = 480;
        clutSize = (short)(clutWidth * clutHeight * 2 + 0xc);
      }
      case BPP_8 -> {
        flags |= 0b00001001;
        clutWidth = 256;
        clutHeight = 1;
        clutX = 0;
        clutY = 480;
        clutSize = (short)(clutWidth * clutHeight * 2 + 0xc);
      }
      case BPP_16 -> {
        flags |= 0b00000010;
      }
      case BPP_24 -> {
        flags |= 0b00000011;
      }
    }

    if(this.bpp == Bpp.BPP_4 || this.bpp == Bpp.BPP_8) {
      this.quantize();
    }
  }


  // TODO Fix overflow
  int getMaxVarianceChannel(final IntList indices) {
    long meanR = 0, meanG = 0, meanB = 0;

    int N = indices.size();
    int component = 4;

    for (final Integer index : indices) {
      meanR += this.inPixels.get(index).x;
      meanG += this.inPixels.get(index).y;
      meanB += this.inPixels.get(index).z;
    }

    meanR /= N;
    meanG /= N;
    meanB /= N;

    long varR = 0, varG = 0, varB = 0;

    for (final Integer index : indices) {
      varR += Math.abs(this.inPixels.get(index).x - meanR);
      varG += Math.abs(this.inPixels.get(index).y - meanG);
      varB += Math.abs(this.inPixels.get(index).z - meanB);
    }

    int max = 0;
    if(varG > varR) max = 1;
    if(varB > varR) max = 2;
    if(varG > varB) max = 1;

    return max;
  }

  private void medianCutIndices(final IntList indices, final int depth) {
    LOGGER.info("Indices size: %s", indices.size());
    if(depth == 0 || indices.size() <= 1) {
      for(int i = 0; i < indices.size(); i++) {
        // Replace pixels for exporting quantized image
        inPixels.set(indices.getInt(i), inPixels.get(indices.getInt(0)));

        switch(this.bpp) {
          // Pack 2 indices into 1 byte here
          case BPP_4 -> {
            if((i & 1) == 0) continue;
            outPixels.set(indices.getInt(i), (byte)(palette.size() << 4));
            outPixels.set(indices.getInt(i - 1), (byte)(palette.size()));
          }
          case BPP_8 -> {
            outPixels.set(indices.getInt(i), (byte)(palette.size()));
          }
          // TODO
          case BPP_16 -> {
            // short colour = (short)((1 << 15)
            //     | ((inPixels.get(indices.getInt(0)).z >> 3) << 10)
            //     | ((inPixels.get(indices.getInt(0)).y >> 3) << 5)
            //     | (inPixels.get(indices.getInt(0)).x >> 3));
            // outPixels.set(indices.getInt(i), colour);
          }
          case BPP_24 -> {

          }
        }
      }
      // Write to palette for textures with CLUTs
      if(this.bpp == Bpp.BPP_4 || this.bpp == Bpp.BPP_8) {
        ///ABGR1555
        short colour = (short)((1 << 15)
            | ((inPixels.get(indices.getInt(0)).z >> 3) << 10)
            | ((inPixels.get(indices.getInt(0)).y >> 3) << 5)
            | (inPixels.get(indices.getInt(0)).x >> 3));

        this.palette.add(colour);
      }
      return;
    }

    final int mid = indices.size() / 2;
    final int maxVarianceChannel = this.getMaxVarianceChannel(indices);
    indices.sort((a, b) -> {
      final Vector3i ca = inPixels.get(a);
      final Vector3i cb = inPixels.get(b);

      if(maxVarianceChannel == 0) return Integer.compare(ca.x, cb.x);
      if(maxVarianceChannel == 1) return Integer.compare(ca.y, cb.y);
      return Integer.compare(ca.z, cb.z);
    });

    this.medianCutIndices(indices.subList(0, mid), depth - 1);
    this.medianCutIndices(indices.subList(mid, indices.size()), depth - 1);
  }

  public void quantize() {
    final IntArrayList indices = new IntArrayList();

    indices.addAll(IntStream.range(0, this.inPixels.size()).boxed().toList());

    medianCutIndices(indices, this.bpp.val);

    final byte[] flattened = new byte[inPixels.size() * 3];
    for(int i = 0; i < inPixels.size(); i++) {
      flattened[i * 3] =    (byte)inPixels.get(i).x;
      flattened[i * 3 + 1] = (byte)inPixels.get(i).y;
      flattened[i * 3 + 2] = (byte)inPixels.get(i).z;
    }
    ByteBuffer buffer = BufferUtils.createByteBuffer(flattened.length);
    buffer.put(flattened);
    buffer.flip();

    stbi_write_bmp("quantized.bmp", width, height, 3, buffer);
  }

  public void writeData(final FileData fileData) {
    final IntRef offset = new IntRef();

    fileData.writeByte(offset, this.magic);
    fileData.writeByte(offset, this.version);
    fileData.writeShort(offset, this.reserved);
    fileData.writeInt(offset, this.flags);

    if(this.bpp == Bpp.BPP_4 || this.bpp == Bpp.BPP_8) {
      fileData.writeInt(offset, clutSize);
      fileData.writeShort(offset, clutX);
      fileData.writeShort(offset, clutY);
      fileData.writeShort(offset, clutWidth);
      fileData.writeShort(offset, clutHeight);

      for(final short colour : this.palette) {
        fileData.writeShort(offset, colour);
      }
    }

    fileData.writeInt(offset, this.pixelSize);
    fileData.writeShort(offset, this.pixelX);
    fileData.writeShort(offset, this.pixelY);
    fileData.writeShort(offset, this.pixelWidth);
    fileData.writeShort(offset, this.pixelHeight);

    for(final short data : this.outPixels) {
      fileData.writeShort(offset, data);
    }
  }
}
