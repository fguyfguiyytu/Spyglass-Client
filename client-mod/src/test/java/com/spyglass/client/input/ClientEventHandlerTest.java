package com.spyglass.client.input;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.ModuleManager;
import com.spyglass.client.module.TestModule;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.junit.Test;
import org.lwjgl.input.Keyboard;

import static org.junit.Assert.assertEquals;

public class ClientEventHandlerTest {
    @Test
    public void forwardsOnlyEndPhaseClientTicks() {
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule("Tick Module", ModuleCategory.MISC, new Keybind(Keyboard.KEY_R));
        manager.register(module);
        module.setEnabled(true);
        ClientEventHandler handler = new ClientEventHandler(manager);

        handler.onClientTick(new TickEvent.ClientTickEvent(TickEvent.Phase.START));
        handler.onClientTick(new TickEvent.ClientTickEvent(TickEvent.Phase.END));
        handler.onClientTick(new TickEvent.ClientTickEvent(TickEvent.Phase.END));

        assertEquals(2, module.getTickCount());
    }
}
