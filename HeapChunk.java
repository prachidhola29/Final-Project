// Name: Prachi Dhola
// Z-ID: Z2049365

// HeapChunk.java
// Module 5: tracks one allocated chunk on a process's heap.
// Each Alloc creates one of these; FreeMemory removes it.

public class HeapChunk {
    // virtual address where this chunk starts
    int startAddress;

    // size of the chunk in bytes
    int size;

    public HeapChunk(int startAddress, int size) {
        this.startAddress = startAddress;
        this.size         = size;
    }
}