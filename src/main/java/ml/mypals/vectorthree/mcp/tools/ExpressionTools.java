package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.core.expression.ExpressionBinding;
import ml.mypals.vectorthree.core.expression.GlobalVariable;
import ml.mypals.vectorthree.fb.expression.ExpressionBindings;
import ml.mypals.vectorthree.fb.expression.ExpressionTargets;
import ml.mypals.vectorthree.fb.expression.Globals;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.game.Editor;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;

import java.util.ArrayList;
import java.util.List;

public final class ExpressionTools {
    private ExpressionTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("list_expressions",
                "Lists a track's parameters that can be driven by an expression (alias, text or number, component count) and the expressions already on it. "
                        + "The language is described in the vector3://expressions resource.",
                Schema.object().integer("track", "Track index", true),
                args -> ClientThread.call(() -> list(args.integer("track"))));
        tools.add("set_expression",
                "Adds, replaces or removes the expression on one parameter of a track. parameter is an alias from list_expressions "
                        + "(position, rotation, color, text, ...). Number parameters take an expression such as value + vec(0, sin(time * 2) * 0.5, 0); "
                        + "text parameters take a template with {expressions}, e.g. {floor(time)} s. Returns the result or error at the playhead.",
                Schema.object().integer("track", "Track index", true).string("parameter", "Parameter alias", true)
                        .integer("component", "Drive only this component (0 = x / r, 1 = y / g, ...); default all", false)
                        .string("code", "Expression source; omit or null to remove the expression", false)
                        .bool("enabled", "Default true", false),
                args -> ClientThread.call(() -> set(args)));
        tools.add("set_global",
                "Defines, changes or (with no code) removes a global variable of the replay, read by every expression as global.<name>.",
                Schema.object().string("name", "Identifier: letters, digits, _", true).string("code", "Expression source; omit to remove", false),
                args -> ClientThread.call(() -> global(args)));
    }

    private static ToolResult list(int index) {
        return ToolResult.json(Editor.read(scene -> {
            KeyframeTrack track = Editor.track(scene, index);
            JsonObject json = new JsonObject();
            JsonArray parameters = new JsonArray();
            for (ExpressionTargets.Target target : ExpressionTargets.of(track)) {
                JsonObject parameter = new JsonObject();
                parameter.addProperty("parameter", target.alias());
                parameter.addProperty("kind", target.text() ? "text" : "number");
                if (target.size() > 1) parameter.addProperty("components", target.size());
                parameters.add(parameter);
            }
            json.add("parameters", parameters);
            json.add("expressions", bindings(track));
            JsonArray globals = new JsonArray();
            for (GlobalVariable global : Globals.of(scene)) {
                JsonObject item = new JsonObject();
                item.addProperty("name", global.name());
                item.addProperty("code", global.source());
                globals.add(item);
            }
            json.add("globals", globals);
            return json;
        }));
    }

    private static JsonArray bindings(KeyframeTrack track) {
        List<ExpressionTargets.Target> targets = ExpressionTargets.of(track);
        JsonArray list = new JsonArray();
        for (ExpressionBinding binding : ExpressionBindings.of(track)) {
            JsonObject item = new JsonObject();
            String alias = binding.widget();
            for (ExpressionTargets.Target target : targets) if (target.widget().equals(binding.widget())) alias = target.alias();
            item.addProperty("parameter", alias);
            if (binding.component() != ExpressionBinding.ALL) item.addProperty("component", binding.component());
            item.addProperty("code", binding.source());
            item.addProperty("enabled", binding.enabled());
            ExpressionBindings.Status status = ExpressionBindings.status(track, binding);
            if (status != null && status.error() != null) item.addProperty("error", status.error());
            else if (status != null && status.result() != null) item.addProperty("result", status.result().text());
            list.add(item);
        }
        return list;
    }

    private static ToolResult set(Args args) {
        int index = args.integer("track");
        String parameter = args.string("parameter");
        int component = args.integer("component", ExpressionBinding.ALL);
        String code = args.has("code") ? args.string("code") : null;
        Editor.write(scene -> {
            KeyframeTrack track = Editor.track(scene, index);
            ExpressionTargets.Target target = null;
            List<String> aliases = new ArrayList<>();
            for (ExpressionTargets.Target candidate : ExpressionTargets.of(track)) {
                aliases.add(candidate.alias());
                if (candidate.alias().equals(parameter)) target = candidate;
            }
            if (target == null) throw new ToolException("Track " + index + " has no parameter \"" + parameter + "\" (it has: " + aliases + ")");
            if (component != ExpressionBinding.ALL && (component < 0 || component >= target.size())) {
                throw new ToolException(parameter + " has " + target.size() + " component(s)");
            }
            if (code == null) {
                ExpressionBindings.put(track, target.widget(), component, null);
                return null;
            }
            String error = ExpressionTargets.check(code, target.text());
            if (error != null) throw new ToolException("Expression does not compile: " + error);
            ExpressionBindings.put(track, target.widget(), component,
                    new ExpressionBinding(target.widget(), component, code, args.bool("enabled", true)));
            return null;
        });
        return ToolResult.json(Editor.read(scene -> bindings(Editor.track(scene, index))));
    }

    private static ToolResult global(Args args) {
        String name = args.string("name");
        if (!Globals.validName(name)) throw new ToolException("Invalid name " + name);
        String code = args.has("code") ? args.string("code") : null;
        if (code != null) {
            String error = ExpressionTargets.check(code, false);
            if (error != null) throw new ToolException("Expression does not compile: " + error);
        }
        return ToolResult.json(Editor.write(scene -> {
            List<GlobalVariable> next = new ArrayList<>();
            boolean placed = false;
            for (GlobalVariable global : Globals.of(scene)) {
                if (!global.name().equals(name)) next.add(global);
                else if (code != null && !placed) {
                    next.add(global.withSource(code));
                    placed = true;
                }
            }
            if (code != null && !placed) next.add(new GlobalVariable(name, code));
            Globals.set(scene, next);
            JsonArray globals = new JsonArray();
            for (GlobalVariable global : next) {
                JsonObject item = new JsonObject();
                item.addProperty("name", global.name());
                item.addProperty("code", global.source());
                Globals.Status status = Globals.status(global.name());
                if (status != null && status.error() != null) item.addProperty("error", status.error());
                globals.add(item);
            }
            return globals;
        }));
    }
}
