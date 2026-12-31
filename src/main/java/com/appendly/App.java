package com.appendly;

import java.io.IOException;

public class App {
    public static void main(String[] args) throws IOException {
        System.out.println("Hello World!");

        AppendlyEngine engine = new AppendlyEngine();
        engine.put("rohit", "name", "RohitSaha");
        engine.put("rohit", "age", "22");
        engine.put("rohit", "role", "engineer");

        System.out.print(engine.get("rohit", "name") + '\n' + engine.get("rohit", "role"));

        engine.delete("rohit", "age");
        engine.compact("rohit");
    }
}
