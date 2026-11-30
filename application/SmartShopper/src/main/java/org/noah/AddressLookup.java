package org.noah;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Pattern;

final class AddressLookup {
    private static final String ENDPOINT =
            "https://geocoding.geo.census.gov/geocoder/locations/onelineaddress";
    private static final Pattern COORDINATES = Pattern.compile("\"coordinates\"\\s*:\\s*\\{([^}]*)}");
    private static final Pattern LONGITUDE = coordinate("x");
    private static final Pattern LATITUDE = coordinate("y");

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();

    GroceryCatalog.Location find(String address) throws IOException, InterruptedException
    {
        // Encode the address for the Census request
        String query = URLEncoder.encode(address, StandardCharsets.UTF_8);
        var request = HttpRequest.newBuilder(URI.create(ENDPOINT + "?address=" + query
                        + "&benchmark=Public_AR_Current&format=json"))
                .timeout(Duration.ofSeconds(10)).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200)
        {
            throw new IOException("Address lookup returned " + response.statusCode());
        }
        return firstMatch(response.body());
    }

    static GroceryCatalog.Location firstMatch(String json) throws IOException
    {
        // Pull the coordinates out of the first match
        var coordinates = COORDINATES.matcher(json);
        // An empty match list means the address could not be found
        if (!coordinates.find())
        {
            if (Pattern.compile("\"addressMatches\"\\s*:\\s*\\[\\s*]").matcher(json).find())
            {
                return null;
            }
            throw new IOException("Address lookup did not return coordinates");
        }
        // Census calls longitude x and latitude y. Sure, why not.
        var latitude = LATITUDE.matcher(coordinates.group(1));
        var longitude = LONGITUDE.matcher(coordinates.group(1));
        if (!latitude.find() || !longitude.find())
        {
            throw new IOException("Address lookup returned incomplete coordinates");
        }
        return new GroceryCatalog.Location(Double.parseDouble(latitude.group(1)),
                Double.parseDouble(longitude.group(1)));
    }

    private static Pattern coordinate(String axis)
    {
        return Pattern.compile("\"" + axis + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)");
    }
}
