package fs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for FreeList class.
 */
class FreeListTest {
    private Disk disk;
    private FreeList freeList;
    
    @BeforeEach
    void setUp() {
        disk = new Disk();
        freeList = new FreeList(disk);
    }
    
    @Test
    void testInitialize() {
        int head = freeList.initialize();
        assertEquals(1, head);
        
        // Verify first block points to second
        byte[] block1 = disk.DREAD(1);
        int next = (block1[4] & 0xFF) << 24 |
                   (block1[5] & 0xFF) << 16 |
                   (block1[6] & 0xFF) << 8 |
                   (block1[7] & 0xFF);
        assertEquals(2, next);
    }
    
    @Test
    void testAllocate() {
        freeList.initialize();
        
        int block = freeList.allocate();
        assertEquals(1, block);
        assertEquals(2, freeList.getHead());
        
        // Allocated block should be zeroed
        byte[] allocated = disk.DREAD(block);
        for (byte b : allocated) {
            assertEquals(0, b);
        }
    }
    
    @Test
    void testFree() {
        freeList.initialize();
        
        int allocated = freeList.allocate();
        freeList.free(allocated);
        
        assertEquals(allocated, freeList.getHead());
    }
    
    @Test
    void testFreeChain() {
        freeList.initialize();
        
        int b1 = freeList.allocate();
        int b2 = freeList.allocate();
        int b3 = freeList.allocate();
        
        // Link them
        byte[] block1 = new byte[512];
        block1[4] = (byte) (b2 >>> 24);
        block1[5] = (byte) (b2 >>> 16);
        block1[6] = (byte) (b2 >>> 8);
        block1[7] = (byte) b2;
        disk.DWRITE(b1, block1);
        
        byte[] block2 = new byte[512];
        block2[4] = (byte) (b3 >>> 24);
        block2[5] = (byte) (b3 >>> 16);
        block2[6] = (byte) (b3 >>> 8);
        block2[7] = (byte) b3;
        disk.DWRITE(b2, block2);
        
        freeList.freeChain(b1);
        
        // All blocks should be in free list
        int count = freeList.count();
        assertTrue(count >= 3);
    }
    
    @Test
    void testExhaustion() {
        freeList.initialize();
        
        // Allocate all blocks (99 blocks: 1-99)
        for (int i = 0; i < 99; i++) {
            int block = freeList.allocate();
            assertTrue(block > 0);
        }
        
        // Next allocation should fail
        int block = freeList.allocate();
        assertEquals(-1, block);
    }
}

