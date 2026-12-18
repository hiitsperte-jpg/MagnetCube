package com.matthew.magnetcube;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * OpenGL ES 2.0 renderer. Draws the collision-boundary box, the virtual magnet
 * and the main cube, stepping the physics with real frame time. Pure framework
 * GL: no NDK, no third-party math library (android.opengl.Matrix is used).
 */
public class CubeRenderer implements GLSurfaceView.Renderer {

    private static final String VERTEX_SHADER =
            "uniform mat4 uMVPMatrix;\n" +
            "uniform mat4 uModelMatrix;\n" +
            "attribute vec4 aPosition;\n" +
            "attribute vec3 aNormal;\n" +
            "varying vec3 vNormal;\n" +
            "void main() {\n" +
            "    mat3 normalMat = mat3(uModelMatrix[0].xyz, uModelMatrix[1].xyz, uModelMatrix[2].xyz);\n" +
            "    vNormal = normalMat * aNormal;\n" +
            "    gl_Position = uMVPMatrix * aPosition;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "precision mediump float;\n" +
            "uniform vec4 uColor;\n" +
            "uniform vec3 uLightDir;\n" +
            "uniform float uEmissive;\n" +
            "uniform float uUnlit;\n" +
            "varying vec3 vNormal;\n" +
            "void main() {\n" +
            "    if (uUnlit > 0.5) {\n" +
            "        gl_FragColor = uColor;\n" +
            "    } else {\n" +
            "        vec3 n = normalize(vNormal);\n" +
            "        float diff = max(dot(n, normalize(uLightDir)), 0.0);\n" +
            "        float rim = pow(1.0 - abs(dot(n, vec3(0.0, 0.0, 1.0))), 2.5) * 0.4;\n" +
            "        vec3 lit = uColor.rgb * (0.28 + 0.85 * diff);\n" +
            "        vec3 glow = uColor.rgb * 1.7 + vec3(0.05, 0.25, 0.35);\n" +
            "        vec3 col = mix(lit, glow, clamp(uEmissive, 0.0, 1.0)) + rim * uColor.rgb;\n" +
            "        gl_FragColor = vec4(col, uColor.a);\n" +
            "    }\n" +
            "}\n";

    private final PhysicsEngine physics;

    private int program;
    private int aPosition;
    private int aNormal;
    private int uMVP;
    private int uModel;
    private int uColor;
    private int uLight;
    private int uEmissive;
    private int uUnlit;

    private FloatBuffer cubePosBuf;
    private FloatBuffer cubeNormBuf;
    private FloatBuffer cornerVerts;
    private ShortBuffer cubeTris;
    private ShortBuffer cubeEdges;
    private int cubeTriCount;
    private int cubeEdgeCount;

    private final float[] projection = new float[16];
    private final float[] view = new float[16];
    private final float[] model = new float[16];
    private final float[] viewModel = new float[16];
    private final float[] mvp = new float[16];
    private final float[] lightDir = {0.4f, 0.75f, 0.55f};

    private long lastFrameNanos = 0L;
    private float timeSeconds = 0f;

    public CubeRenderer(PhysicsEngine engine) {
        physics = engine;
    }

    /** Not used by MainActivity (it calls physics directly); kept for API parity. */
    public void setFieldDelta(float dx, float dy, float dz) {
        physics.setFieldDelta(dx, dy, dz, 0f, false);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.02f, 0.03f, 0.055f, 1f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
        GLES20.glCullFace(GLES20.GL_BACK);
        GLES20.glFrontFace(GLES20.GL_CCW);

        int vertex = loadShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fragment = loadShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, vertex);
        GLES20.glAttachShader(program, fragment);
        GLES20.glLinkProgram(program);
        int[] status = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(program);
            GLES20.glDeleteProgram(program);
            throw new IllegalStateException("Shader link failed: " + log);
        }

        aPosition = GLES20.glGetAttribLocation(program, "aPosition");
        aNormal = GLES20.glGetAttribLocation(program, "aNormal");
        uMVP = GLES20.glGetUniformLocation(program, "uMVPMatrix");
        uModel = GLES20.glGetUniformLocation(program, "uModelMatrix");
        uColor = GLES20.glGetUniformLocation(program, "uColor");
        uLight = GLES20.glGetUniformLocation(program, "uLightDir");
        uEmissive = GLES20.glGetUniformLocation(program, "uEmissive");
        uUnlit = GLES20.glGetUniformLocation(program, "uUnlit");

        buildCubeGeometry();
        lastFrameNanos = 0L;
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        float aspect = (height > 0) ? (float) width / (float) height : 1f;
        Matrix.perspectiveM(projection, 0, 48f, aspect, 0.1f, 100f);
        Matrix.setLookAtM(view, 0,
                0f, 0.9f, 4.6f,
                0f, 0f, 0f,
                0f, 1f, 0f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt;
        if (lastFrameNanos == 0L) {
            dt = 0.016f;
        } else {
            dt = (now - lastFrameNanos) / 1000000000f;
        }
        lastFrameNanos = now;
        timeSeconds += dt;

        physics.update(dt);

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glUseProgram(program);
        GLES20.glUniform3f(uLight, lightDir[0], lightDir[1], lightDir[2]);

        float pulse = 0.7f + 0.3f * (float) Math.sin(timeSeconds * 3.1);

        // 1. Collision boundary box: dim cyan wire.
        Matrix.setIdentityM(model, 0);
        Matrix.scaleM(model, 0, PhysicsEngine.BOUND, PhysicsEngine.BOUND, PhysicsEngine.BOUND);
        drawEdges(model, new float[]{0.07f, 0.36f, 0.50f, 0.30f});

        // 2. Virtual magnet: small emissive cyan body, spinning.
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, physics.magnetPos[0], physics.magnetPos[1], physics.magnetPos[2]);
        Matrix.rotateM(model, 0, physics.cubeSpinDeg * 1.7f, 0f, 1f, 0f);
        Matrix.rotateM(model, 0, 35f, 1f, 0f, 0f);
        Matrix.scaleM(model, 0, 0.14f, 0.14f, 0.14f);
        drawMesh(model, new float[]{0.15f, 0.95f, 1.0f, 1.0f}, pulse * 0.85f);

        // 3. The main cube: deep blue with bright cyan edges, chasing the magnet.
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, physics.cubePos[0], physics.cubePos[1], physics.cubePos[2]);
        Matrix.rotateM(model, 0, physics.cubeSpinDeg, 0f, 1f, 0f);
        Matrix.rotateM(model, 0, 24f, 1f, 0f, 0f);
        Matrix.scaleM(model, 0, 0.62f, 0.62f, 0.62f);
        drawMesh(model, new float[]{0.10f, 0.38f, 0.62f, 1.0f}, 0.0f);
        drawEdges(model, new float[]{0.25f, 0.80f, 1.0f, 0.8f});
    }

    private void drawMesh(float[] m, float[] color, float emissive) {
        Matrix.multiplyMM(viewModel, 0, view, 0, m, 0);
        Matrix.multiplyMM(mvp, 0, projection, 0, viewModel, 0);

        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, m, 0);
        GLES20.glUniform4fv(uColor, 1, color, 0);
        GLES20.glUniform1f(uEmissive, emissive);
        GLES20.glUniform1f(uUnlit, 0f);

        cubePosBuf.position(0);
        GLES20.glVertexAttribPointer(aPosition, 3, GLES20.GL_FLOAT, false, 12, cubePosBuf);
        GLES20.glEnableVertexAttribArray(aPosition);
        cubeNormBuf.position(0);
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 12, cubeNormBuf);
        GLES20.glEnableVertexAttribArray(aNormal);

        cubeTris.position(0);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, cubeTriCount, GLES20.GL_UNSIGNED_SHORT, cubeTris);

        GLES20.glDisableVertexAttribArray(aNormal);
    }

    private void drawEdges(float[] m, float[] color) {
        Matrix.multiplyMM(viewModel, 0, view, 0, m, 0);
        Matrix.multiplyMM(mvp, 0, projection, 0, viewModel, 0);

        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, m, 0);
        GLES20.glUniform4fv(uColor, 1, color, 0);
        GLES20.glUniform1f(uEmissive, 0f);
        GLES20.glUniform1f(uUnlit, 1f);
        GLES20.glLineWidth(1.5f);

        cornerVerts.position(0);
        GLES20.glVertexAttribPointer(aPosition, 3, GLES20.GL_FLOAT, false, 12, cornerVerts);
        GLES20.glEnableVertexAttribArray(aPosition);
        GLES20.glDisableVertexAttribArray(aNormal);

        cubeEdges.position(0);
        GLES20.glDrawElements(GLES20.GL_LINES, cubeEdgeCount, GLES20.GL_UNSIGNED_SHORT, cubeEdges);
    }

    private int loadShader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new IllegalStateException("Shader compile failed: " + log);
        }
        return shader;
    }

    /**
     * Unit cube centred on the origin: 24 vertices (one set per face for crisp
     * normals) plus the 8 hull corners for the wireframe edges.
     */
    private void buildCubeGeometry() {
        float s = 1f;
        float[][] faces = new float[6][];
        // Each row: 12 position floats then 12 normal floats (4 verts per face).
        faces[0] = new float[]{ s,-s,-s,  s, s,-s,  s, s, s,  s,-s, s,   1,0,0, 1,0,0, 1,0,0, 1,0,0 };   // +X
        faces[1] = new float[]{-s,-s, s, -s, s, s, -s, s,-s, -s,-s,-s,  -1,0,0, -1,0,0, -1,0,0, -1,0,0 }; // -X
        faces[2] = new float[]{-s, s,-s, -s, s, s,  s, s, s,  s, s,-s,   0,1,0, 0,1,0, 0,1,0, 0,1,0 };   // +Y
        faces[3] = new float[]{-s,-s, s, -s,-s,-s,  s,-s,-s,  s,-s, s,   0,-1,0, 0,-1,0, 0,-1,0, 0,-1,0 }; // -Y
        faces[4] = new float[]{-s,-s, s,  s,-s, s,  s, s, s, -s, s, s,   0,0,1, 0,0,1, 0,0,1, 0,0,1 };   // +Z
        faces[5] = new float[]{ s,-s,-s, -s,-s,-s, -s, s,-s,  s, s,-s,   0,0,-1, 0,0,-1, 0,0,-1, 0,0,-1 }; // -Z

        float[] positions = new float[24 * 3];
        float[] normals = new float[24 * 3];
        int o = 0;
        int n = 0;
        for (int f = 0; f < 6; f++) {
            for (int v = 0; v < 4; v++) {
                positions[o++] = faces[f][v * 3];
                positions[o++] = faces[f][v * 3 + 1];
                positions[o++] = faces[f][v * 3 + 2];
                normals[n++] = faces[f][12 + v * 3];
                normals[n++] = faces[f][12 + v * 3 + 1];
                normals[n++] = faces[f][12 + v * 3 + 2];
            }
        }

        short[] tris = new short[36];
        int t = 0;
        for (int f = 0; f < 6; f++) {
            short base = (short) (f * 4);
            tris[t++] = base;
            tris[t++] = (short) (base + 1);
            tris[t++] = (short) (base + 2);
            tris[t++] = base;
            tris[t++] = (short) (base + 2);
            tris[t++] = (short) (base + 3);
        }
        cubeTriCount = tris.length;

        float[] corners = {
                -s, -s, -s,  s, -s, -s,  s,  s, -s,  -s,  s, -s,
                -s, -s,  s,  s, -s,  s,  s,  s,  s,  -s,  s,  s
        };

        short[] edges = {
                0, 1, 1, 2, 2, 3, 3, 0,
                4, 5, 5, 6, 6, 7, 7, 4,
                0, 4, 1, 5, 2, 6, 3, 7
        };
        cubeEdgeCount = edges.length;

        cubePosBuf = newFloatBuffer(positions);
        cubeNormBuf = newFloatBuffer(normals);
        cornerVerts = newFloatBuffer(corners);
        cubeTris = newShortBuffer(tris);
        cubeEdges = newShortBuffer(edges);
    }

    private static FloatBuffer newFloatBuffer(float[] data) {
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length * 4);
        bb.order(ByteOrder.nativeOrder());
        FloatBuffer fb = bb.asFloatBuffer();
        fb.put(data);
        fb.position(0);
        return fb;
    }

    private static ShortBuffer newShortBuffer(short[] data) {
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length * 2);
        bb.order(ByteOrder.nativeOrder());
        ShortBuffer sb = bb.asShortBuffer();
        sb.put(data);
        sb.position(0);
        return sb;
    }
}
