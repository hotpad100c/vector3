package ml.mypals.vectorthree.fb;

import net.minecraft.client.Minecraft;
import ml.mypals.vectorthree.mc.window.SecondWindow;
import static org.lwjgl.glfw.GLFW.*;

/** Flashback 0.43.6 uses the Minecraft GLFW window for physical modifiers. */
public final class InputHelper {
    private InputHelper(){}
    private static long window(){return SecondWindow.focused()?SecondWindow.handle():Minecraft.getInstance().getWindow().handle();}
    private static boolean key(int left,int right){return glfwGetKey(window(),left)==GLFW_PRESS || glfwGetKey(window(),right)==GLFW_PRESS;}
    public static boolean isShiftDownRaw(){return key(GLFW_KEY_LEFT_SHIFT,GLFW_KEY_RIGHT_SHIFT);}
    public static boolean isCtrlDownRaw(){return key(GLFW_KEY_LEFT_CONTROL,GLFW_KEY_RIGHT_CONTROL);}
    public static boolean isAltDownRaw(){return key(GLFW_KEY_LEFT_ALT,GLFW_KEY_RIGHT_ALT);}
    public static boolean isMouseDownRaw(int button){return glfwGetMouseButton(window(),button)==GLFW_PRESS;}
}
