import net.minecraftforge.installer.InstallerAction;
import net.minecraftforge.installer.ServerInstall;
import com.google.common.base.Predicates;
import java.io.File;

/**
 * Tiny headless bridge around the official Forge 1.8.9 installer classes.
 * Compiled with JDK 8 target; the Forge installer JAR supplies its dependencies.
 */
public final class ForgeHeadless {
    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("usage: ForgeHeadless <minecraft-directory>");
            System.exit(2);
        }
        ServerInstall.headless = true;
        boolean ok = InstallerAction.CLIENT.run(new File(args[0]), Predicates.alwaysTrue());
        System.exit(ok ? 0 : 1);
    }
}
