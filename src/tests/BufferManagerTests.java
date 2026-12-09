package tests;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.ByteBuffer;

import buffer.BufferManager;
import buffer.BufferManagerException;
import buffer.IBufferManager;
import buffer.IBufferManager.ReplacementPolicy;
import disque.DiskManager;
import disque.IDiskManager;
import page.IPageId;
import page.PageId;

public class BufferManagerTests {
	
	public static void main(String[] args) throws Exception {
		
		testSetPolicy(ReplacementPolicy.LRU, ReplacementPolicy.MRU);
        testSetPolicy(ReplacementPolicy.MRU, ReplacementPolicy.LRU);
        testSetPolicyBeforeInit();
        System.out.println("Tests setPolicy : success ! ");
		
        testSaveBuffers();
        System.out.println("Test saveBuffers : success !");
        
        testAllPagesPinned();
        System.out.println("Test allPagesPinned : success !");
        
        testLruUnpinOrder();
        System.out.println("Test lruUnpinOrder : success !");
        
        testFreePageTwice();
        System.out.println("Test freePageTwice : success !");
        
        testDirtyPageEviction();
        System.out.println("Test dirtyPageEviction : success !");

        testEqualPageIds();
        System.out.println("Test equalPageIds : success !");
	}
	
	private static void testSetPolicy(ReplacementPolicy nowPolicy, ReplacementPolicy newPolicy ) throws Exception {
		int pageSize = 4;
		int bufferCount = 2;
		
		Path directory = Files.createTempDirectory("sgbd-test-");
		IDiskManager diskManager = new DiskManager();
		diskManager.Init(directory.toString(), pageSize);
		
		IPageId a = diskManager.AllocPage();
		IPageId b = diskManager.AllocPage();
		IPageId c = diskManager.AllocPage();
		
		IBufferManager bm = new BufferManager();
		bm.init(pageSize, bufferCount, nowPolicy, diskManager);
		
		bm.getPage(a);
        bm.freePage(a, false);
        bm.getPage(b);
        bm.freePage(b, false);

        bm.setPolicy(newPolicy);

        try {
            bm.setPolicy(null);
            throw new AssertionError("setPolicy(null) doit lever une exception.");
        } catch (BufferManagerException expected) {
            // La politique précédente doit rester active.
        }

        bm.getPage(c);

        IPageId evicted = newPolicy == ReplacementPolicy.LRU ? a : b;
        IPageId remaining = newPolicy == ReplacementPolicy.LRU ? b : a;

        if (bm.getPinCount(remaining) != 0 || bm.getPinCount(c) != 1) {
            throw new AssertionError("État du buffer incorrect après passage à " + newPolicy);
        }

        try {
            bm.getPinCount(evicted);
            throw new AssertionError(newPolicy + " doit évincer la page " + evicted);
        } catch (BufferManagerException expected) {
            // La page attendue a bien été évincée.
        }

        bm.freePage(c, false);
    }
	
	private static void testSetPolicyBeforeInit() throws Exception {
		IBufferManager bm = new BufferManager();
		try {
			bm.setPolicy(ReplacementPolicy.LRU);
			throw new AssertionError("setPolicy doit échouer avant init !");
		} catch (BufferManagerException expected) {
			// BufferManager doit être initialisé
		}
	}
	
	private static void testSaveBuffers() throws Exception {
		Path directory = Files.createTempDirectory("sgbd-test-sb-");
		int pageSize = Integer.BYTES;

	    IDiskManager disk = new DiskManager();
	    disk.Init(directory.toString(), pageSize);
	    IPageId page = disk.AllocPage();

	    ByteBuffer original = ByteBuffer.allocate(pageSize);
	    original.putInt(0, 42);
	    disk.WritePage(page, original);

	    IBufferManager bm = new BufferManager();
	    bm.init(pageSize, 2, ReplacementPolicy.LRU, disk);

	    ByteBuffer cached = bm.getPage(page);
	    bm.getPage(page);
	    if (bm.getPinCount(page) != 2) {
	        throw new AssertionError("Deux appels à getPage doivent donner pinCount = 2.");
	    }

	    cached.putInt(0, 99);
	    bm.freePage(page, true);
	    bm.freePage(page, false);
	    if (bm.getPinCount(page) != 0 || !bm.getDirtyFlag(page)) {
	        throw new AssertionError("La page doit être libérée et rester dirty.");
	    }

	    ByteBuffer onDisk = ByteBuffer.allocate(pageSize);
	    disk.ReadPage(page, onDisk);
	    if (onDisk.getInt(0) != 42) {
	        throw new AssertionError("Avant saveBuffers, le disque doit contenir 42.");
	    }

	    bm.saveBuffers();

	    disk.ReadPage(page, onDisk);
	    if (onDisk.getInt(0) != 99 || bm.getDirtyFlag(page) || bm.getPinCount(page) != 0) {
	        throw new AssertionError("Après saveBuffers, le disque doit contenir 99 " + "et la page doit rester en mémoire, propre et sans pin.");
	    }
		
	}
	
	
	private static void testAllPagesPinned() throws Exception {
		int pageSize = 4;
		int bufferCount = 2;
		Path directory = Files.createTempDirectory("sgbd-test-app-");
		
		IDiskManager diskManager = new DiskManager();
		diskManager.Init(directory.toString(), pageSize);
		
		IPageId a = diskManager.AllocPage();
		IPageId b = diskManager.AllocPage();
		IPageId c = diskManager.AllocPage();
		
		IBufferManager bm = new BufferManager();
	    bm.init(pageSize, bufferCount, ReplacementPolicy.LRU, diskManager);

	    bm.getPage(a);
	    bm.getPage(b);

	    try {
	        bm.getPage(c);
	        throw new AssertionError("Le chargement de C doit échouer : A et B sont épinglées !");
	    } catch (BufferManagerException expected) {
	        // Toutes les pages du buffer sont épinglées.
	    }

	    if (bm.getPinCount(a) != 1 || bm.getPinCount(b) != 1) {
	        throw new AssertionError("A et B doivent rester épinglées après l'échec !");
	    }

	    bm.freePage(a, false);
	    bm.getPage(c);

	    if (bm.getPinCount(b) != 1 || bm.getPinCount(c) != 1) {
	        throw new AssertionError("C doit être chargée et B doit rester épinglée !");
	    }
	    bm.freePage(b, false);
	    bm.freePage(c, false);
			
	}
	
	private static void testLruUnpinOrder() throws Exception {
		int pageSize = 4;
		int bufferCount = 2;
		Path directory = Files.createTempDirectory("sgbd-test-luo-");
		
		IDiskManager diskManager = new DiskManager();
		diskManager.Init(directory.toString(), pageSize);
		
		IPageId a = diskManager.AllocPage();
		IPageId b = diskManager.AllocPage();
		IPageId c = diskManager.AllocPage();
		
		IBufferManager bm = new BufferManager();
		bm.init(pageSize, bufferCount, ReplacementPolicy.LRU, diskManager);
		
		bm.getPage(a);
		bm.getPage(b);
		bm.freePage(b, false);
		bm.freePage(a, false);
		bm.getPage(c);
		
		try {
			bm.getPinCount(b);
			throw new AssertionError("LRU doit évincer B, qui a été libérée en premier !");
		} catch (BufferManagerException expected) {
			//B a bien été évincée
		}
		if (bm.getPinCount(a) != 0 || bm.getPinCount(c)!= 1) {
			throw new AssertionError("A doit rester dans le buffer et C doit être epinglée !");
		}
		
		bm.freePage(c, false);
	}
	
	private static void testFreePageTwice() throws Exception {
		int pageSize = 4;
		Path directory = Files.createTempDirectory("sgbd-test-fpt-");
		
		IDiskManager diskManager = new DiskManager();
	    diskManager.Init(directory.toString(), pageSize);
	    IPageId page = diskManager.AllocPage();

	    IBufferManager bm = new BufferManager();
	    bm.init(pageSize, 1, ReplacementPolicy.LRU, diskManager);

	    bm.getPage(page);
	    bm.freePage(page, false);

	    try {
	        bm.freePage(page, true);
	        throw new AssertionError("Le deuxième appel à freePage doit lever une exception.");
	    } catch (BufferManagerException expected) {
	        // La page était déjà libérée.
	    }

	    if (bm.getPinCount(page) != 0) {
	        throw new AssertionError("Le pinCount doit rester à 0 après l'échec.");
	    }

	    if (bm.getDirtyFlag(page)) {
	        throw new AssertionError("La page doit rester propre après l'échec.");
	    }
		
	}
	
	private static void testDirtyPageEviction() throws Exception {
	    int pageSize = 4;
	    Path directory = Files.createTempDirectory("sgbd-test-eviction-");

	    IDiskManager diskManager = new DiskManager();
	    diskManager.Init(directory.toString(), pageSize);

	    IPageId a = diskManager.AllocPage();
	    IPageId b = diskManager.AllocPage();

	    ByteBuffer original = ByteBuffer.allocate(pageSize);
	    original.putInt(0, 42);
	    diskManager.WritePage(a, original);

	    IBufferManager bm = new BufferManager();
	    bm.init(pageSize, 1, ReplacementPolicy.LRU, diskManager);

	    bm.getPage(a).putInt(0, 99);
	    bm.freePage(a, true);

	    ByteBuffer onDisk = ByteBuffer.allocate(pageSize);
	    diskManager.ReadPage(a, onDisk);
	    if (onDisk.getInt(0) != 42) {
	        throw new AssertionError("Avant l'éviction, le disque doit contenir 42");
	    }

	    bm.getPage(b);

	    diskManager.ReadPage(a, onDisk);
	    if (onDisk.getInt(0) != 99) {
	        throw new AssertionError("L'éviction doit sauvegarder la page A sur le disque");
	    }

	    bm.freePage(b, false);
	}

	private static void testEqualPageIds() throws Exception {
	    int pageSize = 4;
	    Path directory = Files.createTempDirectory("sgbd-test-page-id-");

	    IDiskManager diskManager = new DiskManager();
	    diskManager.Init(directory.toString(), pageSize);

	    PageId original = (PageId) diskManager.AllocPage();
	    IPageId samePage = new PageId(original.getIndex());

	    IBufferManager bm = new BufferManager();
	    bm.init(pageSize, 1, ReplacementPolicy.LRU, diskManager);

	    bm.getPage(original);
	    bm.getPage(samePage);

	    if (bm.getPinCount(original) != 2 || bm.getPinCount(samePage) != 2) {
	        throw new AssertionError("Deux identifiants égaux doivent partager la même frame");
	    }

	    bm.freePage(original, false);
	    bm.freePage(samePage, false);
	}

}
