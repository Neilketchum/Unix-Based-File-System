package fs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for Disk class.
 */
class DiskTest {
    private Disk disk;
    
    @BeforeEach
    void setUp() {
        disk = new Disk();
    }
    
    @Test
    void testDiskSize() {
        assertEquals(100, disk.getTotalBlocks());
        assertEquals(512, disk.getBlockSize());
    }
    
    @Test
    void testDREADDWRITE() {
        byte[] data = new byte[512];
        data[0] = (byte) 0xAB;
        data[511] = (byte) 0xCD;
        
        disk.DWRITE(0, data);
        byte[] read = disk.DREAD(0);
        
        assertEquals(512, read.length);
        assertEquals((byte) 0xAB, read[0]);
        assertEquals((byte) 0xCD, read[511]);
    }
    
    @Test
    void testBoundsCheck() {
        assertThrows(IllegalArgumentException.class, () -> disk.DREAD(-1));
        assertThrows(IllegalArgumentException.class, () -> disk.DREAD(100));
        assertThrows(IllegalArgumentException.class, () -> disk.DWRITE(-1, new byte[512]));
        assertThrows(IllegalArgumentException.class, () -> disk.DWRITE(100, new byte[512]));
        assertThrows(IllegalArgumentException.class, () -> disk.DWRITE(0, new byte[511]));
        assertThrows(IllegalArgumentException.class, () -> disk.DWRITE(0, new byte[513]));
    }
    
    @Test
    void testMultipleBlocks() {
        for (int i = 0; i < 10; i++) {
            byte[] data = new byte[512];
            data[0] = (byte) i;
            disk.DWRITE(i, data);
        }
        
        for (int i = 0; i < 10; i++) {
            byte[] read = disk.DREAD(i);
            assertEquals((byte) i, read[0]);
        }
    }
}

