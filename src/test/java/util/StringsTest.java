package util;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for Strings utility class.
 */
class StringsTest {
    
    @Test
    void testEncodeDecodeFixedWidth() {
        String input = "HELLO";
        byte[] encoded = Strings.encodeFixedWidth(input, 9);
        assertEquals(9, encoded.length);
        
        String decoded = Strings.decodeFixedWidth(encoded, 0, 9);
        assertEquals("HELLO", decoded.trim());
    }
    
    @Test
    void testSplitPath() {
        List<String> components = Strings.splitPath("FILEA");
        assertEquals(1, components.size());
        assertEquals("FILEA", components.get(0));
        
        components = Strings.splitPath("DIRA/FILEA");
        assertEquals(2, components.size());
        assertEquals("DIRA", components.get(0));
        assertEquals("FILEA", components.get(1));
        
        components = Strings.splitPath("DIRA/DIRB/FILEC");
        assertEquals(3, components.size());
        assertEquals("DIRA", components.get(0));
        assertEquals("DIRB", components.get(1));
        assertEquals("FILEC", components.get(2));
    }
    
    @Test
    void testNormalizeName() {
        assertEquals("HELLO", Strings.normalizeName("hello"));
        assertEquals("HELLO", Strings.normalizeName("HELLO"));
        assertEquals("WORLD", Strings.normalizeName("World"));
    }
    
    @Test
    void testIsValidName() {
        assertTrue(Strings.isValidName("FILEA"));
        assertTrue(Strings.isValidName("A"));
        assertTrue(Strings.isValidName("ABCDEFGHI"));
        assertFalse(Strings.isValidName(""));
        assertFalse(Strings.isValidName("ABCDEFGHIJ")); // Too long (10 chars)
        assertFalse(Strings.isValidName("FILE1")); // Contains digit
        assertFalse(Strings.isValidName("FILE-1")); // Invalid char
    }
}

