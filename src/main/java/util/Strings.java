package util;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Utility class for string operations, encoding, and path manipulation.
 * 
 * <p>Handles fixed-width ASCII encoding, name validation, and path splitting
 * for the file system. All names are restricted to 9 alphabetic characters
 * (A-Z), and paths are separated by forward slashes.
 */
public final class Strings {
    private static final int MAX_NAME_LENGTH = 9;
    
    private Strings() {
        // Utility class - no instantiation
    }
    
    /**
     * Encodes a string to a fixed-width ASCII byte array, left-justified and
     * space-padded to the specified width.
     * 
     * @param s the string to encode
     * @param width the target width in bytes
     * @return the encoded byte array
     * @throws IllegalArgumentException if s contains non-ASCII characters or exceeds width
     */
    public static byte[] encodeFixedWidth(String s, int width) {
        if (s == null) {
            s = "";
        }
        byte[] bytes = s.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length > width) {
            throw new IllegalArgumentException(
                "String exceeds width " + width + ": " + s);
        }
        byte[] result = new byte[width];
        System.arraycopy(bytes, 0, result, 0, bytes.length);
        // Rest is already zero-initialized, but we explicitly pad with spaces
        for (int i = bytes.length; i < width; i++) {
            result[i] = ' ';
        }
        return result;
    }
    
    /**
     * Decodes a fixed-width ASCII byte array to a string, trimming trailing spaces.
     * 
     * @param bytes the byte array to decode
     * @param offset the starting offset in bytes
     * @param length the number of bytes to decode
     * @return the decoded and trimmed string
     */
    public static String decodeFixedWidth(byte[] bytes, int offset, int length) {
        byte[] nameBytes = new byte[length];
        System.arraycopy(bytes, offset, nameBytes, 0, length);
        // Trim trailing spaces
        int end = length;
        while (end > 0 && nameBytes[end - 1] == ' ') {
            end--;
        }
        return new String(nameBytes, 0, end, StandardCharsets.US_ASCII);
    }
    
    /**
     * Validates that a name contains only alphabetic characters (A-Z, case-insensitive)
     * and does not exceed the maximum length.
     * 
     * @param name the name to validate
     * @return true if valid, false otherwise
     */
    public static boolean isValidName(String name) {
        if (name == null || name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            return false;
        }
        for (char c : name.toCharArray()) {
            if (!Character.isLetter(c)) {
                return false;
            }
        }
        return true;
    }
    
    /**
     * Normalizes a name by converting to uppercase.
     * 
     * @param name the name to normalize
     * @return the uppercase version of the name
     */
    public static String normalizeName(String name) {
        return name != null ? name.toUpperCase() : "";
    }
    
    /**
     * Splits a path into its component names.
     * 
     * <p>Handles both absolute paths (starting with /) and relative paths.
     * Empty components are ignored. Each component must be a valid name.
     * 
     * @param path the path string (e.g., "SAMPLE", "SUB/SAMPLE", "SUB1/SUB2/SAMPLE")
     * @return a list of path components (names)
     * @throws IllegalArgumentException if any component is invalid
     */
    public static List<String> splitPath(String path) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("Path cannot be null or empty");
        }
        // Remove leading/trailing slashes and split
        String normalized = path.startsWith("/") ? path.substring(1) : path;
        normalized = normalized.endsWith("/") ? normalized.substring(0, normalized.length() - 1) : normalized;
        
        if (normalized.isEmpty()) {
            return new ArrayList<>(); // Root path
        }
        
        String[] components = normalized.split("/");
        List<String> result = new ArrayList<>();
        for (String component : components) {
            if (!component.isEmpty()) {
                String normalizedComponent = normalizeName(component);
                if (!isValidName(component)) {
                    throw new IllegalArgumentException(
                        "Invalid path component: " + component + 
                        " (must be 1-9 alphabetic characters)");
                }
                result.add(normalizedComponent);
            }
        }
        return result;
    }
    
    /**
     * Gets the maximum allowed name length.
     * 
     * @return the maximum name length (9)
     */
    public static int getMaxNameLength() {
        return MAX_NAME_LENGTH;
    }
}

