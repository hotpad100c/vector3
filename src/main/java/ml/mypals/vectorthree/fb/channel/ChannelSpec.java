package ml.mypals.vectorthree.fb.channel;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface ChannelSpec<R> {
    List<String> channels(Collection<Keyframe> keyframes);

    @Nullable R result(KeyframeChange change);

    KeyframeChange change(R value);

    R compose(R base, Map<String, R> byChannel);

    boolean same(R a, R b, String channel);

    String label(String channel);

    default @Nullable Keyframe keyframe(R value, Keyframe template) {
        return null;
    }

    default Map<String, String> labels() {
        return Map.of();
    }

    default @Nullable String channelOfLabel(String label) {
        for (Map.Entry<String, String> entry : labels().entrySet()) {
            if (net.minecraft.client.resources.language.I18n.get(entry.getKey()).equals(label)) return entry.getValue();
        }
        return null;
    }

    default @Nullable R result(Keyframe keyframe) {
        return result(keyframe.createChange());
    }

    default Set<String> changed(R before, R after, Collection<String> channels) {
        Set<String> changed = new LinkedHashSet<>();
        for (String channel : channels) if (!same(before, after, channel)) changed.add(channel);
        return changed;
    }
}
