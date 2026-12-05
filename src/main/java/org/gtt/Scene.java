package org.gtt;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.assimp.*;
import org.lwjgl.system.MemoryStack;


import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Path;
import java.util.ArrayList;

import static org.lwjgl.stb.STBImage.*;
import static org.lwjgl.system.MemoryStack.stackPush;

public class Scene {
  private static final Logger LOGGER = LogManager.getFormatterLogger(Scene.class);

  public final ArrayList<Node> nodes = new ArrayList<>();
  public final ArrayList<Material> materials = new ArrayList<>();
  public final ArrayList<Mesh> meshes = new ArrayList<>();
  public final ArrayList<ByteBuffer> textures = new ArrayList<>();

  public Scene(final Path filePath) {
    final AIScene scene = Assimp.aiImportFile(filePath.toString(), Assimp.aiProcess_Triangulate | Assimp.aiProcess_ImproveCacheLocality | Assimp.aiProcess_CalcTangentSpace | Assimp.aiProcess_SortByPType);
    LOGGER.info("Scene imported: %s", filePath.toString());

    // Textures
    for(int textureIndex = 0; textureIndex < scene.mNumTextures(); textureIndex++) {
      final AITexture AItexture = AITexture.create(scene.mTextures().get(textureIndex));
      final ByteBuffer imageBuffer = AItexture.pcDataCompressed();
      try(final MemoryStack stack = stackPush()) {
        final IntBuffer w = stack.mallocInt(1);
        final IntBuffer h = stack.mallocInt(1);
        final IntBuffer comp = stack.mallocInt(1);

        final ByteBuffer buffer = stbi_load_from_memory(imageBuffer, w, h, comp, 3);
        if(buffer == null) {
          throw new RuntimeException("Failed to load image: " + stbi_failure_reason());
        }

        final Tim tim = new Tim(buffer, w.get(0), h.get(0), Bpp.BPP_24);
        buffer.flip();
        stbi_image_free(buffer);
      }
    }

    // -- MATERIALS --
    if(scene.mNumMaterials() != 0) {
      for(int materialIndex = 0; materialIndex < scene.mNumMaterials(); materialIndex++) {
        final AIMaterial aiMaterial = AIMaterial.create(scene.mMaterials().get(materialIndex));

        final AIString name = AIString.create();
        Assimp.aiGetMaterialString(aiMaterial, Assimp.AI_MATKEY_NAME, 0, 0, name);

        final Material material = new Material(name.dataString());
        LOGGER.info("Found material: %s", material.name);
        name.free();

        final AIColor4D color = AIColor4D.create();
        Assimp.aiGetMaterialColor(aiMaterial, Assimp.AI_MATKEY_BASE_COLOR, Assimp.aiTextureType_NONE, 0, color);
        material.colour = new Vector4f(color.r(), color.g(), color.b(), color.a());

        final AIString alphaModeStr = AIString.calloc();
        final int result = Assimp.aiGetMaterialString(
            aiMaterial,
            Assimp.AI_MATKEY_GLTF_ALPHAMODE,
            0,
            0,
            alphaModeStr
        );
        if(result == Assimp.aiReturn_SUCCESS && !alphaModeStr.dataString().equals("OPAQUE")) {
          LOGGER.info("Material %s is set translucent", material.name);
          material.translucent = true;
        }
        alphaModeStr.free();

        materials.add(material);
      }
    }

    // -- MESHES --
    for(int meshIndex = 0; meshIndex < scene.mNumMeshes(); meshIndex++) {
      final Mesh mesh = new Mesh();
      final AIMesh aiMesh = AIMesh.create(scene.mMeshes().get(meshIndex));

      mesh.materialIndex = aiMesh.mMaterialIndex();

      final AIFace.Buffer faces = aiMesh.mFaces();
      final AIVector3D.Buffer vertices = aiMesh.mVertices();
      final AIVector3D.Buffer normals = aiMesh.mNormals();
      final AIColor4D.Buffer vertexColours = aiMesh.mColors(0);
      final AIVector3D.Buffer uvs = aiMesh.mTextureCoords(0);

      while(faces.hasRemaining()) {
        final AIFace face = faces.get();

        for(int i = 0; i < face.mNumIndices(); i++) {
          final int vertexIndex = face.mIndices().get(i);
          final AIVector3D vertex = vertices.get(vertexIndex);
          final AIVector3D normal = normals.get(vertexIndex);
          final AIVector3D uv = uvs.get(vertexIndex);

          mesh.vertices.add(new Vector3f(vertex.x(), vertex.y(), vertex.z()));
          mesh.normals.add(new Vector3f(normal.x(), normal.y(), normal.z()));
          mesh.uvs.add(new Vector2f(uv.x(), 1.0f - uv.z()));
          // If vertex colours exist, override material colours
          if(vertexColours != null) {
            final AIColor4D colour = vertexColours.get(vertexIndex);
            materials.get(mesh.materialIndex).colour = new Vector4f(colour.r(), colour.g(), colour.b(), colour.a());
          }
        }
      }

      meshes.add(mesh);
    }

    // -- NODES --


    Assimp.aiReleaseImport(scene);
  }

  public class Node {
    public final ArrayList<Integer> meshRefs = new ArrayList<>();
  }

  public class Material {
    public final String name;

    public Vector4f colour = new Vector4f();
    public boolean translucent;
    public int textureIndex;

    public Material(final String name) {
      this.name = name;
    }
  }

  public class Mesh {
    public final ArrayList<Vector3f> vertices = new ArrayList<>();
    public final ArrayList<Vector3f> normals = new ArrayList<>();
    public final ArrayList<Vector2f> uvs = new ArrayList<>();
    public final ArrayList<Integer> indices = new ArrayList<>();

    // note to self:
    // this is correct, each mesh has one reference to the material used
    public int materialIndex;
  }
}
