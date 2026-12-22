package qa.codec;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraftforge.fml.common.network.handshake.FMLHandshakeMessage;
import net.minecraftforge.fml.common.network.handshake.FMLHandshakeMessage.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Uses published FML packet codecs, not a running game: no GUI, world, or injected registries. */
public final class FmlCodec {
    // The phase driver is a fixture. Packet encoders/decoders and phase ordinals come from the
    // selected loader. It does not instantiate Minecraft, evaluate client mods, or inject blocks.
    private final String profile;
    private final boolean testMod;
    private final boolean bop;
    private final Map<String, Enum<?>> states = new HashMap<>();
    private Enum<?> state;
    private int registries;
    private int entries;

    FmlCodec(String profile, boolean testMod, boolean bop) throws Exception {
        var type = Class.forName("net.minecraftforge.fml.common.network.handshake.FMLHandshakeClientState");
        for (Object o : type.getEnumConstants()) {
            Enum<?> phase = (Enum<?>) o;
            states.put(phase.name(), phase);
        }
        state = states.get("HELLO");
        this.profile = profile;
        this.testMod = testMod;
        this.bop = bop;
    }

    static void send(int id, FMLHandshakeMessage message) {
        ByteBuf bytes = Unpooled.buffer();
        try {
            bytes.writeByte(id);
            message.toBytes(bytes);
            byte[] packet = new byte[bytes.readableBytes()];
            bytes.readBytes(packet);
            System.out.println("SEND " + Base64.getEncoder().encodeToString(packet));
        } finally { bytes.release(); }
    }

    void ack(Enum<?> next) {
        HandshakeAck message = new HandshakeAck();
        ByteBuf phase = Unpooled.buffer(1).writeByte(state.ordinal());
        try { message.fromBytes(phase); } finally { phase.release(); }
        send(-1, message);
        System.out.println("ACK " + state.name() + " " + state.ordinal());
        state = next;
    }

    void expect(int expected, int actual) {
        if (expected != actual) throw new IllegalArgumentException("unexpected FML value " + actual + " for " + state);
    }

    void receive(byte[] packet) {
        ByteBuf input = Unpooled.wrappedBuffer(packet);
        try {
            int id = input.readByte();
            switch (state.name()) {
                case "HELLO" -> {
                    expect(0, id);
                    var hello = new ServerHello();
                    hello.fromBytes(input);
                    expect(2, hello.protocolVersion());
                    System.out.println("HELLO " + hello.protocolVersion() + " " + hello.overrideDim());
                    send(1, new ClientHello());
                    ModList mods = new ModList();
                    mods.modList().put("minecraft", "1.12.2");
                    mods.modList().put("mcp", "9.42");
                    mods.modList().put("FML", "8.0.99.99");
                    mods.modList().put("forge", "14.23.5.2864");
                    if (profile.equals("outlands")) {
                        mods.modList().put("outlands", "0.14.1");
                        mods.modList().put("mixin", "0.17.11+mixin.0.8.7");
                        mods.modList().put("mixinbooter", "11.18");
                        mods.modList().put("configanytime", "3.0");
                    }
                    if (testMod) mods.modList().put("catlandstest", "1.0.0");
                    if (bop) mods.modList().put("biomesoplenty", "7.0.1.2445");
                    System.out.println("CLIENT_MODS " + mods.modList());
                    send(2, mods);
                    state = states.get("WAITINGSERVERDATA");
                }
                case "WAITINGSERVERDATA" -> {
                    expect(2, id);
                    ModList mods = new ModList();
                    mods.fromBytes(input);
                    if (!"14.23.5.2864".equals(mods.modList().get("forge"))) throw new IOException("wrong server");
                    if (testMod && !"1.0.0".equals(mods.modList().get("catlandstest"))) throw new IOException("missing test mod");
                    if (bop && !"7.0.1.2445".equals(mods.modList().get("biomesoplenty"))) throw new IOException("missing BOP");
                    System.out.println("SERVER_MODS " + mods.modList());
                    ack(states.get("WAITINGSERVERCOMPLETE"));
                }
                case "WAITINGSERVERCOMPLETE" -> {
                    expect(3, id);
                    RegistryData data = new RegistryData();
                    data.fromBytes(input);
                    registries++;
                    entries += data.getIdMap().size();
                    Object name = data.getName();
                    System.out.println("REGISTRY " + name + " " + data.getIdMap().size());
                    if (!data.hasMore()) ack(states.get("PENDINGCOMPLETE"));
                }
                case "PENDINGCOMPLETE", "COMPLETE" -> {
                    expect(-1, id);
                    int phase = input.getByte(input.readerIndex());
                    expect(state == states.get("PENDINGCOMPLETE") ? 2 : 3, phase);
                    new HandshakeAck().fromBytes(input);
                    ack(state == states.get("PENDINGCOMPLETE") ? states.get("COMPLETE") : states.get("DONE"));
                    if (state == states.get("DONE")) {
                        if (registries == 0 || entries == 0) throw new IOException("empty registry snapshot");
                        System.out.println("COMPLETE " + registries + " " + entries);
                    }
                }
                default -> throw new IllegalStateException(state.toString());
            }
            if (input.isReadable()) throw new IOException("trailing bytes: " + input.readableBytes());
        } catch (IOException e) { throw new UncheckedIOException(e); }
        finally { input.release(); }
    }

    public static void main(String[] args) throws Exception {
        FmlCodec test = new FmlCodec(args[0], Arrays.asList(args).contains("testmod"), Arrays.asList(args).contains("bop"));
        System.out.println("READY " + FMLHandshakeMessage.class.getProtectionDomain().getCodeSource().getLocation());
        try (var lines = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            for (String line; (line = lines.readLine()) != null;) test.receive(Base64.getDecoder().decode(line));
        }
    }
}
