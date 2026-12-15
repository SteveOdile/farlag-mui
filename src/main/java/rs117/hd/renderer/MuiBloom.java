package rs117.hd.renderer;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import static org.lwjgl.opengl.GL33C.*;

public final class MuiBloom {
    private int program, vao, width, height;
    private final int[] textures = new int[3];
    private final int[] fbos = new int[3];

    private static int shader(int type, String name) {
        int id = glCreateShader(type);
        try (InputStream in = MuiBloom.class.getResourceAsStream("/rs117/hd/mui/" + name)) {
            if (in == null) throw new IllegalStateException("Missing " + name);
            glShaderSource(id, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            glCompileShader(id);
            if (glGetShaderi(id, GL_COMPILE_STATUS) == GL_FALSE)
                throw new IllegalStateException(glGetShaderInfoLog(id));
            return id;
        } catch (Exception e) {
            glDeleteShader(id);
            throw new IllegalStateException(e);
        }
    }

    private void initialize() {
        if (program != 0) return;
        int vs = 0, fs = 0;
        try {
            vs = shader(GL_VERTEX_SHADER, "bloom_vert.glsl");
            fs = shader(GL_FRAGMENT_SHADER, "bloom_frag.glsl");
            program = glCreateProgram();
            glAttachShader(program, vs);
            glAttachShader(program, fs);
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE)
                throw new IllegalStateException(glGetProgramInfoLog(program));
            vao = glGenVertexArrays();
        } catch (RuntimeException e) {
            destroy();
            throw e;
        } finally {
            if (vs != 0) glDeleteShader(vs);
            if (fs != 0) glDeleteShader(fs);
        }
    }

    private void resize(int w, int h) {
        if (width == w && height == h) return;
        releaseBuffers();
        for (int i = 0; i < 3; i++) {
            textures[i] = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, textures[i]);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, i == 0 ? w : Math.max(1,w/2),
                i == 0 ? h : Math.max(1,h/2), 0, GL_RGBA, GL_FLOAT, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            fbos[i] = glGenFramebuffers();
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbos[i]);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, textures[i], 0);
            if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("Incomplete MUI bloom framebuffer");
        }
        width = w;
        height = h;
    }

    private void pass(int source, int target, int mode, int x, int y, int w, int h, float dx, float dy) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
        glViewport(x,y,w,h);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, source);
        glUniform1i(glGetUniformLocation(program,"passMode"), mode);
        glUniform2f(glGetUniformLocation(program,"direction"), dx,dy);
        glDrawArrays(GL_TRIANGLES,0,3);
    }

    // Caller supplies the scene framebuffer and destination viewport before UI rendering.
    public void render(int source, int target, int w, int h, int[] viewport, float threshold, float intensity, float radius) {
        if (w <= 0 || h <= 0) return;
        int oldProgram = glGetInteger(GL_CURRENT_PROGRAM);
        int oldVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int oldRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int oldDraw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int oldActive = glGetInteger(GL_ACTIVE_TEXTURE);
        int[] oldViewport = new int[4];
        glGetIntegerv(GL_VIEWPORT,oldViewport);
        glActiveTexture(GL_TEXTURE0);
        int oldTex0 = glGetInteger(GL_TEXTURE_BINDING_2D);
        glActiveTexture(GL_TEXTURE1);
        int oldTex1 = glGetInteger(GL_TEXTURE_BINDING_2D);
        int[] caps = {GL_DEPTH_TEST,GL_BLEND,GL_CULL_FACE,GL_SCISSOR_TEST,GL_STENCIL_TEST};
        boolean[] enabled = new boolean[caps.length];
        for (int i=0;i<caps.length;i++) { enabled[i]=glIsEnabled(caps[i]); glDisable(caps[i]); }
        try {
            glActiveTexture(GL_TEXTURE0);
            initialize();
            resize(w,h);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,source);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fbos[0]);
            glBlitFramebuffer(0,0,w,h,0,0,w,h,GL_COLOR_BUFFER_BIT,GL_NEAREST);
            glUseProgram(program);
            glBindVertexArray(vao);
            glUniform1i(glGetUniformLocation(program,"sourceTexture"),0);
            glUniform1i(glGetUniformLocation(program,"bloomTexture"),1);
            glUniform1f(glGetUniformLocation(program,"threshold"),threshold);
            glUniform1f(glGetUniformLocation(program,"intensity"),intensity);
            int bw=Math.max(1,w/2), bh=Math.max(1,h/2);
            pass(textures[0],fbos[1],0,0,0,bw,bh,0,0);
            pass(textures[1],fbos[2],1,0,0,bw,bh,radius/bw,0);
            pass(textures[2],fbos[1],1,0,0,bw,bh,0,radius/bh);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D,textures[1]);
            pass(textures[0],target,2,viewport[0],viewport[1],viewport[2],viewport[3],0,0);
        } finally {
            glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D,oldTex1);
            glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,oldTex0);
            glActiveTexture(oldActive);
            glUseProgram(oldProgram); glBindVertexArray(oldVao);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,oldRead);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,oldDraw);
            glViewport(oldViewport[0],oldViewport[1],oldViewport[2],oldViewport[3]);
            for(int i=0;i<caps.length;i++) if(enabled[i]) glEnable(caps[i]);
        }
    }

    private void releaseBuffers() {
        for(int i=0;i<3;i++) {
            if(fbos[i]!=0) glDeleteFramebuffers(fbos[i]);
            if(textures[i]!=0) glDeleteTextures(textures[i]);
            fbos[i]=textures[i]=0;
        }
        width=height=0;
    }

    public void destroy() {
        releaseBuffers();
        if(program!=0) glDeleteProgram(program);
        if(vao!=0) glDeleteVertexArrays(vao);
        program=vao=0;
    }
}
