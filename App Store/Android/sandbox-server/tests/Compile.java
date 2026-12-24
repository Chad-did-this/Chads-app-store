import javax.tools.ToolProvider;
import java.nio.file.*;
import java.util.*;

class Compile {
    public static void main(String[] args) {
        int result = ToolProvider.getSystemJavaCompiler().run(null, null, null, args);
        if (result != 0) System.exit(result);
    }
}
