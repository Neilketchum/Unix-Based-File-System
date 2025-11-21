package fs;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for FileSystem class.
 */
class FileSystemTest {
    private Disk disk;
    private FileSystem fs;
    
    @BeforeEach
    void setUp() {
        disk = new Disk();
        fs = new FileSystem(disk);
        fs.mount();
    }
    
    @Test
    void testCreateFile() {
        fs.create('U', "FILEA");
        fs.close();
        
        // Verify file exists
        fs.open('I', "FILEA");
        fs.close();
    }
    
    @Test
    void testCreateDirectory() {
        fs.create('D', "DIRA");
        
        // Verify directory exists by creating a file in it
        fs.create('U', "DIRA/FILEA");
        fs.close();
    }
    
    @Test
    void testOpenClose() {
        fs.create('U', "FILEA");
        fs.close();
        
        fs.open('I', "FILEA");
        assertNotNull(fs.currentHandle);
        fs.close();
        
        assertNull(fs.currentHandle);
    }
    
    @Test
    void testWriteRead() throws IOException {
        fs.create('U', "FILEA");
        fs.write(5, "HELLO");
        fs.close();
        
        fs.open('I', "FILEA");
        StringBuilder out = new StringBuilder();
        int read = fs.read(5, out);
        assertEquals(5, read);
        assertEquals("HELLO", out.toString());
        fs.close();
    }
    
    @Test
    void testSeek() {
        fs.create('U', "FILEA");
        fs.write(10, "ABCDEFGHIJ");
        fs.close();
        
        fs.open('U', "FILEA");
        fs.seek(0, 5);
        assertEquals(5, fs.currentHandle.pointer());
        
        fs.seek(-1, 0);
        assertEquals(0, fs.currentHandle.pointer());
        
        fs.seek(+1, -5);
        assertEquals(5, fs.currentHandle.pointer());
        fs.close();
    }
    
    @Test
    void testDelete() {
        fs.create('U', "FILEA");
        fs.close();
        
        fs.delete("FILEA");
        
        // Verify deleted
        assertThrows(IllegalArgumentException.class, () -> fs.open('I', "FILEA"));
    }
    
    @Test
    void testHierarchicalPaths() {
        fs.create('D', "DIRA");
        fs.create('D', "DIRA/DIRB");
        fs.create('U', "DIRA/DIRB/FILEC");
        fs.close();
        
        fs.open('I', "DIRA/DIRB/FILEC");
        fs.close();
    }
}

