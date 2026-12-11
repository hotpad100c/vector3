package ml.mypals.vectorthree.mixin.flashback;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

// getCurrentScene(stamp) needs a lock, which some callers already hold (StampedLock isn't reentrant).
// Flashback 0.50 removed the private lock-free currentScene(), so the scene list is read directly instead.
@Mixin(value = EditorState.class, remap = false)
public interface EditorStateAccessor {
    @Accessor("scenes")
    List<EditorScene> vector3$scenes();
}
