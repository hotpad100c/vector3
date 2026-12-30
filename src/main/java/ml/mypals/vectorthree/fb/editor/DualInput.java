package ml.mypals.vectorthree.fb.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.exporting.AsyncFileDialogs;
import imgui.moulberry90.ImGuiIO;
import ml.mypals.vectorthree.mc.window.SecondWindow;
import net.minecraft.client.Minecraft;
import static org.lwjgl.glfw.GLFW.*;

/** Feed the second GLFW window to Flashback's single ImGui context, without replacing game callbacks. */
public final class DualInput {
    private static final double[] mouseX=new double[1],mouseY=new double[1];
    private static int pressed;
    private static boolean focused=true;
    private DualInput(){}

    public static void attach(long handle){
        pressed=0;
        if(handle==0){
            ReplayUI.getIO().addFocusEvent(Minecraft.getInstance().getWindow().isFocused());
            return;
        }
        focused=Minecraft.getInstance().getWindow().isFocused();
        glfwSetCursorPosCallback(handle,(win,x,y)->activity());
        glfwSetMouseButtonCallback(handle,(win,button,action,mods)->{
            if(!accept() || button<0 || button>=5)return;
            if(action==GLFW_PRESS)pressed|=1<<button;
            activity();
        });
        glfwSetScrollCallback(handle,(win,x,y)->{
            if(accept()){ReplayUI.imguiGlfw.scrollCallback(win,x,y);activity();}
        });
        glfwSetCharCallback(handle,(win,code)->{
            if(accept()){ReplayUI.imguiGlfw.charCallback(win,code);activity();}
        });
        glfwSetKeyCallback(handle,(win,key,scan,action,mods)->{
            if(accept() || action==GLFW_RELEASE){ReplayUI.imguiGlfw.keyCallback(win,key,scan,action,mods);activity();}
        });
    }

    private static boolean accept(){return ReplayUI.isActive() && !AsyncFileDialogs.hasDialog();}
    private static void activity(){Minecraft.getInstance().getFramerateLimitTracker().onInputReceived();}
    private static boolean down(long win,int a,int b){return glfwGetKey(win,a)==GLFW_PRESS || glfwGetKey(win,b)==GLFW_PRESS;}

    public static void update(ImGuiIO io){
        long win=SecondWindow.handle();
        if(win==0 || !DualLayout.frameActive())return;
        boolean secondary=SecondWindow.focused();
        boolean any=secondary || Minecraft.getInstance().getWindow().isFocused();
        if(any!=focused){io.addFocusEvent(any);focused=any;}
        int buttons=pressed;pressed=0;
        if(!any || !accept() || ReplayUI.imguiGlfw.isGrabbed())return;
        boolean dragging=false;
        for(int i=0;i<5;i++){
            boolean held=glfwGetMouseButton(win,i)==GLFW_PRESS || (buttons & (1<<i))!=0;
            if(held)io.setMouseDown(i,true);
            dragging|=held;
        }
        if(secondary){
            io.setKeyCtrl(down(win,GLFW_KEY_LEFT_CONTROL,GLFW_KEY_RIGHT_CONTROL));
            io.setKeyShift(down(win,GLFW_KEY_LEFT_SHIFT,GLFW_KEY_RIGHT_SHIFT));
            io.setKeyAlt(down(win,GLFW_KEY_LEFT_ALT,GLFW_KEY_RIGHT_ALT));
            io.setKeySuper(down(win,GLFW_KEY_LEFT_SUPER,GLFW_KEY_RIGHT_SUPER));
        }
        boolean mainHovered=glfwGetWindowAttrib(Minecraft.getInstance().getWindow().handle(),GLFW_HOVERED)==GLFW_TRUE;
        if(glfwGetWindowAttrib(win,GLFW_HOVERED)==GLFW_TRUE || (dragging && !mainHovered)){
            glfwGetCursorPos(win,mouseX,mouseY);
            float x=DualLayout.secondX()+(float)mouseX[0], y=DualLayout.secondY()+(float)mouseY[0];
            io.setMousePos(x,y);
            ReplayUI.imguiGlfw.rawMouseX=x;ReplayUI.imguiGlfw.rawMouseY=y;
        }else if(secondary && mainHovered){
            glfwGetCursorPos(Minecraft.getInstance().getWindow().handle(),mouseX,mouseY);
            io.setMousePos((float)mouseX[0],(float)mouseY[0]);
        }
    }
}
