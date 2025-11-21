package cli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Paths;

import fs.Disk;
import fs.FileSystem;

/**
 * Command-line interface processor for the file system.
 * 
 * <p>Parses commands from stdin (or a file) and executes them against the
 * file system. Supports the following commands:
 * <ul>
 *   <li>CREATE type name - create a file or directory</li>
 *   <li>OPEN mode name - open a file for reading/writing</li>
 *   <li>CLOSE - close the current file</li>
 *   <li>DELETE name - delete a file or directory</li>
 *   <li>READ n - read n bytes from current file</li>
 *   <li>WRITE n 'data' - write n bytes of data</li>
 *   <li>SEEK base offset - seek to a position in the file</li>
 * </ul>
 * 
 * <p>At end of input, prints the final report: directory tree, file lengths,
 * and block counts.
 */
public final class CommandProcessor {
    private final FileSystem fs;
    
    /**
     * Constructs a command processor.
     * 
     * @param fs the file system instance
     */
    public CommandProcessor(FileSystem fs) {
        this.fs = fs;
    }
    
    /**
     * Runs the command processor, reading commands from stdin.
     * 
     * @param in the input stream
     * @param out the output stream
     * @throws IOException if I/O fails
     */
    public void run(InputStream in, PrintStream out) throws IOException {
        run(new BufferedReader(new InputStreamReader(in)), out);
    }
    
    /**
     * Runs the command processor, reading commands from the given reader.
     * 
     * @param reader the input reader
     * @param out the output stream
     * @throws IOException if I/O fails
     */
    private void run(BufferedReader reader, PrintStream out) throws IOException {
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue; // Skip empty lines and comments
            }
            
            try {
                executeCommand(line, out);
            } catch (Exception e) {
                // On error, continue processing (per spec: well-formed input)
                // But print error for debugging
                out.println("Error: " + e.getMessage());
            }
        }
        
        // Print final report
        StringBuilder report = new StringBuilder();
        fs.printReport(report);
        out.print(report.toString());
    }
    
    /**
     * Executes a single command.
     * 
     * @param line the command line
     * @param out the output stream
     * @throws IOException if I/O fails
     */
    private void executeCommand(String line, PrintStream out) throws IOException {
        String[] parts = line.split("\\s+", 3);
        String command = parts[0].toUpperCase();
        
        switch (command) {
            case "CREATE":
                handleCreate(parts, out);
                break;
            case "OPEN":
                handleOpen(parts, out);
                break;
            case "CLOSE":
                handleClose(out);
                break;
            case "DELETE":
                handleDelete(parts, out);
                break;
            case "READ":
                handleRead(parts, out);
                break;
            case "WRITE":
                handleWrite(parts, out);
                break;
            case "SEEK":
                handleSeek(parts, out);
                break;
            default:
                throw new IllegalArgumentException("Unknown command: " + command);
        }
    }
    
    /**
     * Handles CREATE command: CREATE type name
     */
    private void handleCreate(String[] parts, PrintStream out) {
        if (parts.length < 3) {
            throw new IllegalArgumentException("CREATE requires type and name");
        }
        char type = parts[1].charAt(0);
        String name = parts[2];
        fs.create(type, name);
    }
    
    /**
     * Handles OPEN command: OPEN mode name
     */
    private void handleOpen(String[] parts, PrintStream out) {
        if (parts.length < 3) {
            throw new IllegalArgumentException("OPEN requires mode and name");
        }
        char mode = parts[1].charAt(0);
        String name = parts[2];
        fs.open(mode, name);
    }
    
    /**
     * Handles CLOSE command: CLOSE
     */
    private void handleClose(PrintStream out) {
        fs.close();
    }
    
    /**
     * Handles DELETE command: DELETE name
     */
    private void handleDelete(String[] parts, PrintStream out) {
        if (parts.length < 2) {
            throw new IllegalArgumentException("DELETE requires name");
        }
        String name = parts[1];
        fs.delete(name);
    }
    
    /**
     * Handles READ command: READ n
     */
    private void handleRead(String[] parts, PrintStream out) throws IOException {
        if (parts.length < 2) {
            throw new IllegalArgumentException("READ requires count");
        }
        int n = Integer.parseInt(parts[1]);
        StringBuilder output = new StringBuilder();
        fs.read(n, output);
        out.print(output.toString());
        if (!output.toString().contains("EOF reached")) {
            out.println();
        }
    }
    
    /**
     * Handles WRITE command: WRITE n 'data'
     */
    private void handleWrite(String[] parts, PrintStream out) {
        if (parts.length < 3) {
            throw new IllegalArgumentException("WRITE requires count and data");
        }
        int n = Integer.parseInt(parts[1]);
        String data = extractQuotedString(parts[2]);
        int written = fs.write(n, data);
        if (written < n) {
            out.println("Disk full; wrote " + written + " of " + n + " bytes");
        }
    }
    
    /**
     * Handles SEEK command: SEEK base offset
     */
    private void handleSeek(String[] parts, PrintStream out) {
        if (parts.length < 3) {
            throw new IllegalArgumentException("SEEK requires base and offset");
        }
        int base = Integer.parseInt(parts[1]);
        int offset = Integer.parseInt(parts[2]);
        fs.seek(base, offset);
    }
    
    /**
     * Extracts a single-quoted string from the input.
     * Handles 'data' format, removing quotes.
     */
    private String extractQuotedString(String input) {
        input = input.trim();
        if (input.startsWith("'") && input.endsWith("'")) {
            return input.substring(1, input.length() - 1);
        }
        return input; // Not quoted, return as-is
    }
    
    /**
     * Main entry point for the CLI.
     * 
     * @param args command-line arguments (optional filename to read from)
     */
    public static void main(String[] args) {
        Disk disk = new Disk();
        FileSystem fs = new FileSystem(disk);
        fs.mount();
        
        CommandProcessor processor = new CommandProcessor(fs);
        
        try {
            if (args.length > 0) {
                // Read from file
                String filename = args[0];
                try (BufferedReader reader = Files.newBufferedReader(Paths.get(filename))) {
                    processor.run(reader, System.out);
                }
            } else {
                // Read from stdin
                processor.run(System.in, System.out);
            }
        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }
}

