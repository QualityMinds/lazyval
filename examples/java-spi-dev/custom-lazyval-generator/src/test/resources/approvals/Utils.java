package test;

import scenarios.java.Isbn;

public final class Utils {
     public static String toUpperCase(scenarios.java.Isbn type) {
        if(type == null) {
            return null;
        }
        return type.getValue().toUpperCase();
    }
}