FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY Main.java ShopperServer.java GroceryCatalog.java AddressLookup.java ./
RUN javac -encoding UTF-8 -d out Main.java ShopperServer.java GroceryCatalog.java AddressLookup.java

FROM build AS test
COPY tests/GroceryCatalogTest.java ./tests/
RUN javac -encoding UTF-8 -cp out -d out tests/GroceryCatalogTest.java
CMD ["java", "-cp", "out", "org.noah.GroceryCatalogTest"]

FROM eclipse-temurin:21-jre AS app
WORKDIR /app
COPY --from=build /app/out ./out
COPY data ./data
COPY web ./web
EXPOSE 8080
CMD ["java", "-cp", "out", "org.noah.Main"]
