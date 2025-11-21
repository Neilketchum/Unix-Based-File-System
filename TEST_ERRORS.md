# Test Errors Summary

## Current Status

**Passing Tests:**
- ✅ DiskTest (4/4)
- ✅ FreeListTest (5/5)
- ✅ BlockCodecTest (3/3)
- ✅ StringsTest (4/4)

**Failing Tests:**
- ❌ FileSystemTest (0/7 passing)

## Error Analysis

### Main Issue: Entry Creation/Lookup Failure

All FileSystemTest errors stem from the same root cause: entries are being created but not found afterward.

**Error Pattern:**
```
java.lang.IllegalStateException: Failed to create entry: FILEA
at fs.FileSystem.findOrCreateEntry(FileSystem.java:456)
```

**Root Cause:**
After `addEntryToDirectory()` writes an entry to disk, `lookupEntry()` cannot find it. This suggests:
1. Entry is not being written correctly
2. Entry lookup logic has a bug
3. Name normalization mismatch between write and lookup

### Specific Failures:

1. **testCreateFile**: Entry creation fails lookup after creation
2. **testOpenClose**: Same as above
3. **testWriteRead**: Same as above  
4. **testSeek**: Same as above
5. **testDelete**: Same as above
6. **testCreateDirectory**: Entry creation works, but file in directory fails
7. **testHierarchicalPaths**: "Parent directory not found" - directory lookup failing

## Potential Fixes Needed

1. **FREE pointer update**: Root block's FREE field may not be updated after block allocation
2. **Entry encoding**: Verify entries are written correctly to disk blocks
3. **Lookup logic**: Ensure `findEntryInDirectory()` correctly searches all entries including free ones
4. **Name normalization**: Ensure consistency between write and lookup names

## Next Steps

1. Debug `addEntryToDirectory()` to verify entry is written correctly
2. Debug `lookupEntry()` to see why it can't find the entry
3. Add logging/assertions to trace the entry creation and lookup flow
4. Verify root block FREE field is updated correctly after allocations

