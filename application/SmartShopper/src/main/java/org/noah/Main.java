package org.noah;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;

public class Main {
    public static void main(String[] args) throws IOException
    {
        // Find the folder that has web and data. The server loads both when it starts.
        Path root = projectFiles(args);
        ShopperServer shopper = new ShopperServer(root);

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        // Let the server answer other requests while an address lookup is running.
        server.setExecutor(Executors.newCachedThreadPool());
        // Send every browser request to ShopperServer. It checks the URL from there.
        server.createContext("/", shopper);
        server.start();
        System.out.println("Smart Shopper is running on http://localhost:8080");
    }

    private static Path projectFiles(String[] args)
    {
        if (args.length > 0)
        {
            return Path.of(args[0]);
        }

        // Docker and IntelliJ start the app in different folders
        Path current = Path.of(".");
        if (Files.isRegularFile(current.resolve("web/index.html")))
        {
            return current;
        }
        Path source = current.resolve("src/main/java/org/noah");
        if (Files.isRegularFile(source.resolve("web/index.html")))
        {
            return source;
        }
        return current;
    }
}
