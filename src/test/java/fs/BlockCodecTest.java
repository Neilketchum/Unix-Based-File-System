package fs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for BlockCodec class.
 */
class BlockCodecTest {
    
    @Test
    void testDirectoryBlockRoundTrip() {
        // Create entries list - BlockCodec always creates 31 entries
        List<DirectoryEntry> entries = new ArrayList<>();
        entries.add(new DirectoryEntry('U', "FILEA", 10, (short) 100));
        entries.add(new DirectoryEntry('D', "DIRA", 20, (short) 0));
        entries.add(new DirectoryEntry('U', "FILEB", 30, (short) 200));
        // Fill rest with free entries to make 31 total
        while (entries.size() < 31) {
            entries.add(DirectoryEntry.free());
        }
        
        DirectoryBlock original = new DirectoryBlock(0, 5, 1, entries);
        
        byte[] encoded = BlockCodec.encodeDirectoryBlock(original, true);
        assertEquals(512, encoded.length);
        
        DirectoryBlock decoded = BlockCodec.decodeDirectoryBlock(encoded, true);
        assertEquals(original.back(), decoded.back());
        assertEquals(original.frwd(), decoded.frwd());
        assertEquals(original.free(), decoded.free());
        assertEquals(31, decoded.entries().size()); // Always 31 entries
        // Check first three entries
        assertEquals("FILEA", decoded.entries().get(0).name());
        assertEquals("DIRA", decoded.entries().get(1).name());
        assertEquals("FILEB", decoded.entries().get(2).name());
    }
    
    @Test
    void testDataBlockRoundTrip() {
        byte[] userData = new byte[504];
        for (int i = 0; i < 100; i++) {
            userData[i] = (byte) ('A' + i % 26);
        }
        
        DataBlock original = new DataBlock(5, 7, userData);
        
        byte[] encoded = BlockCodec.encodeDataBlock(original);
        assertEquals(512, encoded.length);
        
        DataBlock decoded = BlockCodec.decodeDataBlock(encoded);
        assertEquals(original.back(), decoded.back());
        assertEquals(original.frwd(), decoded.frwd());
        assertArrayEquals(original.userData(), decoded.userData());
    }
    
    @Test
    void testDirectoryBlockWithFreeEntries() {
        // Create entries list - BlockCodec always creates 31 entries
        List<DirectoryEntry> entries = new ArrayList<>();
        entries.add(new DirectoryEntry('U', "FILEA", 10, (short) 100));
        entries.add(DirectoryEntry.free());
        entries.add(new DirectoryEntry('D', "DIRA", 20, (short) 0));
        // Fill rest with free entries to make 31 total
        while (entries.size() < 31) {
            entries.add(DirectoryEntry.free());
        }
        
        DirectoryBlock block = new DirectoryBlock(0, 0, 1, entries);
        byte[] encoded = BlockCodec.encodeDirectoryBlock(block, true);
        DirectoryBlock decoded = BlockCodec.decodeDirectoryBlock(encoded, true);
        
        assertEquals('F', decoded.entries().get(1).type());
        assertTrue(decoded.entries().get(1).isFree());
    }
}

