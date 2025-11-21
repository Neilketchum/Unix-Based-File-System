package fs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Minimal test to isolate the entry lookup failure issue.
 */
class FileSystemLookupTest {
    private Disk disk;
    private FileSystem fs;
    
    @BeforeEach
    void setUp() {
        disk = new Disk();
        fs = new FileSystem(disk);
        fs.mount();
    }
    
    @Test
    void testSimpleCreateAndLookup() {
        // Create a file
        fs.create('U', "FILEA");
        
        // Try to open it (this calls lookupEntry internally)
        fs.open('I', "FILEA");
        
        // If we get here, the lookup succeeded
        assertNotNull(fs.currentHandle);
        assertTrue(fs.currentHandle.entry().isUserFile());
        assertEquals("FILEA", fs.currentHandle.entry().name());
        
        fs.close();
    }
    
    @Test
    void testLookupAfterCreate() {
        // Create and close
        fs.create('U', "FILEB");
        fs.close();
        
        // Verify we can find it again
        fs.open('I', "FILEB");
        assertNotNull(fs.currentHandle);
        assertEquals("FILEB", fs.currentHandle.entry().name());
        fs.close();
    }
    
    @Test
    void testMultipleEntries() {
        // Create multiple files
        fs.create('U', "FILEA");
        fs.close();
        
        fs.create('U', "FILEB");
        fs.close();
        
        fs.create('U', "FILEC");
        fs.close();
        
        // Verify all can be found
        fs.open('I', "FILEA");
        assertEquals("FILEA", fs.currentHandle.entry().name());
        fs.close();
        
        fs.open('I', "FILEB");
        assertEquals("FILEB", fs.currentHandle.entry().name());
        fs.close();
        
        fs.open('I', "FILEC");
        assertEquals("FILEC", fs.currentHandle.entry().name());
        fs.close();
    }
}

