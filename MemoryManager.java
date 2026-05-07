// Name: Prachi Dhola
// Z-ID: Z2049365

// MemoryManager.java

public class MemoryManager {
    private PhysicalMemory physicalMemory;

    // page size - now passed from command line per spec (Module 2)
    // (was hardcoded to 256)
    private int pageSize;

    // --- Module 4: shared memory ---
    // 10 shared regions; spec says each is 1000 bytes
    private static final int NUM_SHARED_REGIONS = 10;
    private static final int SHARED_REGION_SIZE = 1000;
    // how many physical pages each region needs (depends on page size)
    private int sharedRegionPagesEach;
    // sharedPages[i][j] = physical page j of region i (or -1 if not allocated)
    private int[][] sharedPages;

    // page table: maps virtual page number -> physical page number
    // pageTable[virtualPage] = physicalPage
    // -1 means the page is not mapped
    private int[] pageTable;

    // --- Module 6: per-page flags ---
    // pageValid[v]  = is virtual page v currently in physical memory?
    // pageDirty[v]  = has virtual page v been written to since loaded?
    // These are parallel arrays sized the same as pageTable.
    private boolean[] pageValid;
    private boolean[] pageDirty;

    // track which physical pages are in use
    private boolean[] pageUsed;

    // total number of physical pages
    private int totalPages;

    public MemoryManager(int memorySize, int pageSize) {
        this.pageSize = pageSize;
        physicalMemory = new PhysicalMemory(memorySize);

        totalPages = memorySize / pageSize;

        pageTable = new int[totalPages];
        pageUsed  = new boolean[totalPages];
        pageValid = new boolean[totalPages];
        pageDirty = new boolean[totalPages];

        // initialize: identity mapping, all pages free, all clean, all valid
        // (Module 6 spec: "Mark each page of physical memory as valid. Mark all pages as clean")
        for (int i = 0; i < totalPages; i++) {
            pageTable[i] = i;
            pageUsed[i]  = false;
            pageValid[i] = true;
            pageDirty[i] = false;
        }

        // --- Module 4: pre-allocate shared memory pages ---
        // Each region is 1000 bytes per spec.
        sharedRegionPagesEach = (SHARED_REGION_SIZE + pageSize - 1) / pageSize;
        sharedPages = new int[NUM_SHARED_REGIONS][sharedRegionPagesEach];
        for (int i = 0; i < NUM_SHARED_REGIONS; i++) {
            for (int j = 0; j < sharedRegionPagesEach; j++) {
                int physPage = allocatePage();
                if (physPage == -1) {
                    System.out.println("Error: not enough memory for shared region " + i);
                    sharedPages[i][j] = -1;
                } else {
                    sharedPages[i][j] = physPage;
                }
            }
            System.out.println("[MM] Shared region " + i
                + " -> " + sharedRegionPagesEach + " physical page(s)");
        }
    }

    // --- Module 4: map a shared region into the current process's page table ---
    // virtualPage: the virtual page number to use as the FIRST page of the mapping
    // regionIndex: which shared region (0-9)
    // returns the virtual address of the start of the mapped region, or -1 on error
    public int mapSharedRegion(int regionIndex, int virtualPage) {
        if (regionIndex < 0 || regionIndex >= NUM_SHARED_REGIONS) {
            System.out.println("Error: invalid shared region index: " + regionIndex);
            return -1;
        }
        // map every physical page of this region to consecutive virtual pages
        for (int j = 0; j < sharedRegionPagesEach; j++) {
            int physPage = sharedPages[regionIndex][j];
            if (physPage == -1) {
                System.out.println("Error: shared region " + regionIndex + " page " + j + " not allocated");
                return -1;
            }
            setPageMapping(virtualPage + j, physPage);
        }
        // return the virtual start address
        return virtualPage * pageSize;
    }

    // --- Module 4 fix: get the physical pages that back a shared region ---
    // Used by the OS so it can put these physical pages in the process's
    // workingSetPages so context switches restore the mapping correctly.
    public int[] getSharedPhysicalPages(int regionIndex) {
        if (regionIndex < 0 || regionIndex >= NUM_SHARED_REGIONS) {
            return null;
        }
        return sharedPages[regionIndex];
    }

    // how many pages each shared region needs
    public int getSharedRegionPagesEach() {
        return sharedRegionPagesEach;
    }

    // --- address translation ---
    // Throws a RuntimeException if the access is invalid.
    // The OS catches this and terminates the process per spec.
    // Module 2: split address into (page, offset) using the page size.
    private int translateAddress(int virtualAddress) {
        int virtualPage = virtualAddress / pageSize;
        int offset      = virtualAddress % pageSize;

        if (virtualPage < 0 || virtualPage >= pageTable.length) {
            throw new RuntimeException("Invalid memory access: virtual address "
                + virtualAddress + " (page " + virtualPage + " out of range)");
        }

        int physicalPage = pageTable[virtualPage];
        if (physicalPage == -1) {
            throw new RuntimeException("Invalid memory access: virtual address "
                + virtualAddress + " (page " + virtualPage + " not mapped)");
        }

        return physicalPage * pageSize + offset;
    }

    public byte readByte(int address) {
        int physical = translateAddress(address);
        return physicalMemory.readByte(physical);
    }

    public void writeByte(int address, byte value) {
        int physical = translateAddress(address);
        physicalMemory.writeByte(physical, value);
        // Module 6: mark page dirty on write
        markDirty(address);
    }

    public int readInt(int address) {
        int physical = translateAddress(address);
        return physicalMemory.readInt(physical);
    }

    public void writeInt(int address, int value) {
        int physical = translateAddress(address);
        physicalMemory.writeInt(physical, value);
        // Module 6: mark page dirty on write
        markDirty(address);
    }

    public void writeBytes(int address, byte[] data) {
        for (int i = 0; i < data.length; i++) {
            writeByte(address + i, data[i]);
        }
    }

    // --- Module 6: mark the page containing this virtual address as dirty ---
    private void markDirty(int virtualAddress) {
        int virtualPage = virtualAddress / pageSize;
        if (virtualPage >= 0 && virtualPage < pageDirty.length) {
            pageDirty[virtualPage] = true;
        }
    }

    public void setPageMapping(int virtualPage, int physicalPage) {
        if (virtualPage >= 0 && virtualPage < pageTable.length) {
            pageTable[virtualPage] = physicalPage;
            // Module 6: when we set a real mapping, mark it valid; clearing
            // a mapping (physicalPage == -1) makes it invalid.
            if (physicalPage == -1) {
                pageValid[virtualPage] = false;
                pageDirty[virtualPage] = false;
            } else {
                pageValid[virtualPage] = true;
                pageDirty[virtualPage] = false;
            }
        }
    }

    // --- Module 3 fix: wipe the whole page table on context switch ---
    // This prevents a process from seeing the previous process's pages.
    public void clearPageTable() {
        for (int i = 0; i < pageTable.length; i++) {
            pageTable[i] = -1;
            pageValid[i] = false;
            pageDirty[i] = false;
        }
    }

    public int getPageMapping(int virtualPage) {
        if (virtualPage >= 0 && virtualPage < pageTable.length) {
            return pageTable[virtualPage];
        }
        return -1;
    }

    // --- Module 6: getters for the new flags ---
    public boolean isPageValid(int virtualPage) {
        if (virtualPage >= 0 && virtualPage < pageValid.length) {
            return pageValid[virtualPage];
        }
        return false;
    }

    public boolean isPageDirty(int virtualPage) {
        if (virtualPage >= 0 && virtualPage < pageDirty.length) {
            return pageDirty[virtualPage];
        }
        return false;
    }

    public int allocatePage() {
        for (int i = 0; i < totalPages; i++) {
            if (!pageUsed[i]) {
                pageUsed[i] = true;
                return i;
            }
        }
        return -1;
    }

    public void freePage(int physicalPage) {
        if (physicalPage >= 0 && physicalPage < totalPages) {
            // do not free shared pages
            for (int i = 0; i < NUM_SHARED_REGIONS; i++) {
                for (int j = 0; j < sharedRegionPagesEach; j++) {
                    if (sharedPages[i][j] == physicalPage) {
                        return; // shared pages are never freed
                    }
                }
            }
            pageUsed[physicalPage] = false;
        }
    }

    public void markPageUsed(int physicalPage) {
        if (physicalPage >= 0 && physicalPage < totalPages) {
            pageUsed[physicalPage] = true;
        }
    }

    public void loadToPhysicalPage(int physicalPage, byte[] data, int dataOffset, int length) {
        int startAddress = physicalPage * pageSize;
        for (int i = 0; i < length; i++) {
            if (dataOffset + i < data.length) {
                physicalMemory.writeByte(startAddress + i, data[dataOffset + i]);
            }
        }
    }

    public int getMemorySize() {
        return physicalMemory.getSize();
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public void clear() {
        physicalMemory.clear();
    }
}