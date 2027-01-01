import java.io.File;

public class Roots {
    public static void main(String[] args) {
        for (File root : File.listRoots()) {
            System.out.printf("%s total=%d usable=%d%n", root.getAbsolutePath(), root.getTotalSpace(), root.getUsableSpace());
        }
    }
}
