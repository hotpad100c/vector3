package ml.mypals.vectorthree.mc.window;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.GpuFormat;
import ml.mypals.vectorthree.core.Mod;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.Callbacks;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** The game draws both targets in its own context. Only the final blit runs in the shared context. */
public final class SecondWindow {
    private static long handle;
    private static GLCapabilities capabilities;
    private static int readFbo;
    private static RenderTarget target;
    private static boolean failed, stacked, requested;
    private static int width,height,pixelsX,pixelsY;
    private static final int[] x=new int[1], y=new int[1];

    private SecondWindow() {}
    public static boolean isOpen(){return handle!=0;}
    public static boolean failed(){return failed;}
    public static long handle(){return handle;}
    public static boolean focused(){return isOpen() && glfwGetWindowAttrib(handle,GLFW_FOCUSED)==GLFW_TRUE;}
    public static boolean stackedVertically(){return stacked;}
    public static int logicalWidth(){return width;}
    public static int logicalHeight(){return height;}
    public static int pixelWidth(){return pixelsX;}
    public static int pixelHeight(){return pixelsY;}
    public static RenderTarget imguiTarget(){return target;}
    public static void setImguiTarget(RenderTarget value){target=value;}
    public static void request(boolean open){requested=open;}
    public static boolean supported(){
        return Minecraft.getInstance().getWindow().backend().getName().equalsIgnoreCase("OpenGL");
    }

    private record Bounds(int left,int top,int w,int h){
        int cx(){return left+w/2;}
        int cy(){return top+h/2;}
        long overlap(Bounds b){
            return (long)Math.max(0,Math.min(left+w,b.left+b.w)-Math.max(left,b.left))
                    *Math.max(0,Math.min(top+h,b.top+b.h)-Math.max(top,b.top));
        }
    }

    private static List<Bounds> monitors(long main){
        glfwGetWindowPos(main,x,y);int left=x[0],top=y[0];
        glfwGetWindowSize(main,x,y);
        var window=new Bounds(left,top,x[0],y[0]);
        var monitors=glfwGetMonitors();var screens=new ArrayList<Bounds>();
        int[] w=new int[1],h=new int[1];
        if(monitors!=null)for(int i=0;i<monitors.remaining();i++){
            glfwGetMonitorWorkarea(monitors.get(i),x,y,w,h);
            if(w[0]>0 && h[0]>0)screens.add(new Bounds(x[0],y[0],w[0],h[0]));
        }
        screens.sort(Comparator.comparingLong(window::overlap).reversed());
        return screens;
    }

    /** Window creation/destruction is deferred past GLFW callbacks and ImGui menu rendering. */
    public static void update(){
        if(isOpen() && (!requested || glfwWindowShouldClose(handle))){close();return;}
        if(!isOpen() && requested){
            failed=false;
            try{create();}
            catch(RuntimeException | LinkageError e){
                failed=true;Mod.LOGGER.error("Could not open Vector3 editor window",e);close();return;
            }
        }
        if(!isOpen())return;
        glfwGetWindowSize(handle,x,y);
        if(x[0]>0 && y[0]>0){width=x[0];height=y[0];}
        glfwGetFramebufferSize(handle,x,y);
        if(x[0]>0 && y[0]>0){pixelsX=x[0];pixelsY=y[0];}
        ensureTarget();
    }

    /** Must run while Minecraft's main OpenGL context is current. */
    private static void ensureTarget(){
        if(!isOpen() || pixelsX<=0 || pixelsY<=0)return;
        if(target==null || target.width!=pixelsX || target.height!=pixelsY){
            if(target!=null)target.destroyBuffers();
            target=new TextureTarget("vector3_imgui_second",pixelsX,pixelsY,false,GpuFormat.RGBA8_UNORM);
        }
    }

    private static void create(){
        var window=Minecraft.getInstance().getWindow();
        long main=window.handle();
        if(!supported() || glfwGetCurrentContext()!=main)throw new IllegalStateException("OpenGL main context required");
        var screens=monitors(main);
        if(screens.isEmpty())throw new IllegalStateException("No display work area");
        boolean multi=screens.size()>1;
        Bounds primary=screens.getFirst(),other=multi?screens.get(1):primary;
        stacked=multi && Math.abs(other.cy()-primary.cy())>Math.abs(other.cx()-primary.cx());
        width=pixelsX=Math.min(multi?1440:960,Math.max(480,other.w-64));
        height=pixelsY=Math.min(multi?900:540,Math.max(300,other.h-96));
        try{
            glfwDefaultWindowHints();window.backend().setWindowHints();
            glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
            glfwWindowHint(GLFW_FOCUS_ON_SHOW,GLFW_FALSE);
            glfwWindowHint(GLFW_AUTO_ICONIFY,GLFW_FALSE);
            handle=glfwCreateWindow(width,height,"Vector3 | Flashback",0,main);
        }finally{glfwDefaultWindowHints();window.backend().setWindowHints();}
        if(handle==0)throw new IllegalStateException("GLFW shared context creation failed");
        glfwSetWindowSizeLimits(handle,480,300,GLFW_DONT_CARE,GLFW_DONT_CARE);
        glfwSetWindowPos(handle,multi?other.cx()-width/2:other.left+other.w-width-24,
                multi?other.cy()-height/2:other.top+other.h-height-32);
        var previous=GL.getCapabilities();
        try{
            glfwMakeContextCurrent(handle);
            if(glfwGetCurrentContext()!=handle)throw new IllegalStateException("Cannot switch GLFW context");
            capabilities=GL.createCapabilities();glfwSwapInterval(0);
            readFbo=glGenFramebuffers();
            glClearColor(.09f,.09f,.11f,1);glClear(GL_COLOR_BUFFER_BIT);glfwSwapBuffers(handle);
        }finally{glfwMakeContextCurrent(main);GL.setCapabilities(previous);}
        glfwShowWindow(handle);
        Mod.LOGGER.info("Vector3 editor window opened: {}x{}, {} display(s)",width,height,screens.size());
    }

    public static void drawFrame(RenderTarget content){
        if(!isOpen() || glfwGetWindowAttrib(handle,GLFW_ICONIFIED)!=0)return;
        long main=glfwGetCurrentContext();
        if(main!=Minecraft.getInstance().getWindow().handle())return;
        var previous=GL.getCapabilities();
        long ready=0,done=0;
        try{
            if(content!=null){ready=glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE,0);glFlush();}
            glfwMakeContextCurrent(handle);
            if(glfwGetCurrentContext()!=handle)throw new IllegalStateException("Cannot present secondary context");
            GL.setCapabilities(capabilities);
            if(content==null)glClear(GL_COLOR_BUFFER_BIT);
            else{
                glWaitSync(ready,0,GL_TIMEOUT_IGNORED);
                int texture=((GlTexture)content.getColorTexture()).glId();
                glBindFramebuffer(GL_READ_FRAMEBUFFER,readFbo);
                glFramebufferTexture2D(GL_READ_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texture,0);
                if(glCheckFramebufferStatus(GL_READ_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
                    throw new IllegalStateException("Invalid secondary framebuffer");
                glBlitFramebuffer(0,0,content.width,content.height,0,0,pixelsX,pixelsY,GL_COLOR_BUFFER_BIT,GL_NEAREST);
                glFramebufferTexture2D(GL_READ_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,0,0);
                glBindFramebuffer(GL_READ_FRAMEBUFFER,0);
                done=glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE,0);glFlush();
            }
            glfwSwapBuffers(handle);
        }catch(RuntimeException e){
            Mod.LOGGER.error("Vector3 secondary display failed; reverting to single window",e);
            failed=true;requested=false;
        }finally{
            glfwMakeContextCurrent(main);GL.setCapabilities(previous);
            if(done!=0){glWaitSync(done,0,GL_TIMEOUT_IGNORED);glDeleteSync(done);}
            if(ready!=0)glDeleteSync(ready);
        }
    }

    public static void close(){
        requested=false;
        if(!isOpen())return;
        long old=handle;handle=0;
        Callbacks.glfwFreeCallbacks(old);
        // The context owns its local read FBO. The shared target belongs to Minecraft's context.
        glfwDestroyWindow(old);capabilities=null;readFbo=0;
        if(target!=null){target.destroyBuffers();target=null;}
        Mod.LOGGER.info("Vector3 editor window closed");
    }
}
