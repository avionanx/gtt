package org.gtt;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Vector3f;
import org.joml.Vector3i;
import java.util.ArrayList;

public class TMD {
  private static final Logger LOGGER = LogManager.getFormatterLogger(TMD.class);

  private final int filePtr;
  private final int subfilePtr1;
  private final int subfilePtr2;
  private final int tmdId;
  private final int flags;
  private final int nobjs;

  private final ArrayList<TMDObjectTable> TMDObjectTable = new ArrayList<>();
  private final ArrayList<Vector3i> verts = new ArrayList<>();
  private final ArrayList<Vector3i> normals = new ArrayList<>();

  private final ArrayList<TMDPrimitive> primitives = new ArrayList<>();

  public TMD(final Scene scene) {
    this.filePtr = 0xc;
    this.subfilePtr1 = 0x0;
    this.subfilePtr2 = 0x0;
    this.tmdId = 0x41;
    this.flags = 0x0;
    this.nobjs = scene.meshes.size();

    for(final Scene.Mesh mesh : scene.meshes) {
      for(final Vector3f vertex : mesh.vertices) {
        if((long)vertex.x * 4096 > Integer.MAX_VALUE || (long)vertex.y * 4096 > Integer.MAX_VALUE || (long)vertex.z * 4096 > Integer.MAX_VALUE || (long)vertex.x * 4096 < Integer.MIN_VALUE || (long)vertex.y * 4096 < Integer.MIN_VALUE || (long)vertex.z * 4096 < Integer.MIN_VALUE) {
          throw new ArithmeticException("Vertex out of bounds.");
        }

        this.verts.add(new Vector3i((int)(vertex.x * 4096), (int)(vertex.y * 4096), (int)(vertex.z * 4096)));
      }

      for(final Vector3f normal : mesh.normals) {
        this.normals.add(new Vector3i((int)(normal.x * 4096), (int)(normal.y * 4096), (int)(normal.z * 4096)));
      }
    }

    int vertexCount = 0;
    int normalCount = 0;
    for(int meshIndex = 0; meshIndex < scene.meshes.size(); meshIndex++) {
      final Scene.Mesh mesh = scene.meshes.get(meshIndex);
      final TMDObjectTable tmdObjectTable = new TMDObjectTable();

      tmdObjectTable.nVerts = mesh.vertices.size();
      tmdObjectTable.nNormals = mesh.normals.size();
      tmdObjectTable.nPrimitives = mesh.vertices.size() / 3;

      tmdObjectTable.pVerts = scene.meshes.size() * 0x1c + vertexCount * 0x8;
      tmdObjectTable.pNormals = scene.meshes.size() * 0x1c + mesh.vertices.size() * 0x8 + normalCount * 0x4;
      tmdObjectTable.pPrimitives = scene.meshes.size() * 0x1c + mesh.vertices.size() * 0x8 + mesh.normals.size() * 0x8 + meshIndex * 24;
      vertexCount += mesh.vertices.size();
      normalCount += mesh.normals.size();


      for (int index = 0; index < mesh.vertices.size(); index += 3) {
        final IntRef offset = new IntRef();
        TMDPrimitive primitiveData = new TMDPrimitive();
        final Scene.Material material = scene.materials.get(mesh.materialIndex);
        primitiveData.headers = 0x30000002;
        if(material.translucent) {
          primitiveData.headers |= (0b10 << 24);
        }

        //colors
        primitiveData.packetData.writeByte(offset, (short)(material.colour.x * 255));
        primitiveData.packetData.writeByte(offset, (short)(material.colour.y * 255));
        primitiveData.packetData.writeByte(offset, (short)(material.colour.z * 255));
        primitiveData.packetData.writeByte(offset, 0);

        //indices
        primitiveData.packetData.writeShort(offset, index + 2);
        primitiveData.packetData.writeShort(offset, index + 2);
        primitiveData.packetData.writeShort(offset, index + 1);
        primitiveData.packetData.writeShort(offset, index + 1);
        primitiveData.packetData.writeShort(offset, index);
        primitiveData.packetData.writeShort(offset, index);
        primitives.add(primitiveData);
      }

      TMDObjectTable.add(tmdObjectTable);
    }
  }

  public void writeData(final FileData fileData) {
    final IntRef offset = new IntRef();

    fileData.writeInt(offset, filePtr);
    fileData.writeInt(offset, subfilePtr1);
    fileData.writeInt(offset, subfilePtr2);
    fileData.writeInt(offset, tmdId);
    fileData.writeInt(offset, flags);
    fileData.writeInt(offset, nobjs);

    for(final TMDObjectTable tableEntry : this.TMDObjectTable) {
      fileData.writeInt(offset, tableEntry.pVerts);
      fileData.writeInt(offset, tableEntry.nVerts);
      fileData.writeInt(offset, tableEntry.pNormals);
      fileData.writeInt(offset, tableEntry.nNormals);
      fileData.writeInt(offset, tableEntry.pPrimitives);
      fileData.writeInt(offset, tableEntry.nPrimitives);
      fileData.writeInt(offset, tableEntry.scale);
    };

    for(final Vector3i vertex : this.verts) {
      fileData.writeShort(offset, vertex.x);
      fileData.writeShort(offset, vertex.y);
      fileData.writeShort(offset, vertex.z);
      fileData.writeShort(offset, 0);
    };

    for(final Vector3i normal : this.normals) {
      fileData.writeShort(offset, normal.x);
      fileData.writeShort(offset, normal.y);
      fileData.writeShort(offset, normal.z);
      fileData.writeShort(offset, 0);
    };

    for(final TMDPrimitive primitive : this.primitives) {
      fileData.writeInt(offset, primitive.headers);
      fileData.write(0, primitive.packetData.data, offset, primitive.packetData.size());
    }
  }

  private class TMDObjectTable {
    public int nVerts;
    public int pVerts;

    public int nNormals;
    public int pNormals;

    public int nPrimitives;
    public int pPrimitives;

    public int scale;
  }

  private class TMDPrimitive {
    public int headers;
    public FileData packetData;

    public TMDPrimitive() {
      this.packetData = new ExpandableFileData(1);
    }
  }
}
