package buffer;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import common.DBMSException;
import disque.IDiskManager;
import page.IPageId;

public class BufferManager implements IBufferManager{

    private int pageSize = -1;
    private int bufferCount = -1;
    private ReplacementPolicy policy = null;
    private IDiskManager diskManager = null;
    private boolean initialized = false;

    private final Map<IPageId, Frame> frames = new HashMap<>();
    private final Deque<IPageId> accessOrder = new ArrayDeque<>();
    private long accessCounter = 0;

    private static class Frame {
        ByteBuffer buffer;
        int pinCount = 0;
        boolean dirty = false;
        long lastAccess = 0;
    }

    public BufferManager() {}

    @Override
    public void init(int pageSize, int bufferCount, ReplacementPolicy policy,
            IDiskManager diskManager) throws DBMSException {

        if (initialized) {
            throw new BufferManagerException("init a déjà été appelé sur ce BufferManager.");
        }
        if (pageSize <= 0) {
            throw new BufferManagerException("Taille de page invalide : " + pageSize);
        }
        if (bufferCount <= 0) {
            throw new BufferManagerException("Nombre de buffers invalide : " + bufferCount);
        }
        if (policy == null) {
            throw new BufferManagerException("La politique de remplacement ne doit pas être nulle.");
        }
        if (diskManager == null) {
            throw new BufferManagerException("Le DiskManager ne doit pas être nul.");
        }

        this.pageSize = pageSize;
        this.bufferCount = bufferCount;
        this.policy = policy;
        this.diskManager = diskManager;
        this.frames.clear();
        this.accessOrder.clear();
        this.initialized = true;
    }

    @Override
    public ByteBuffer getPage(IPageId pageId) throws DBMSException {
        checkInit();
        if (pageId == null) {
            throw new BufferManagerException("L'identifiant de page ne doit pas être nul.");
        }

        Frame frame = frames.get(pageId);

        if (frame != null) {
            frame.pinCount++;
            return frame.buffer;
        }

        if (frames.size() >= bufferCount) {
            IPageId victimId = chooseVictim();
            if (victimId == null) {
                throw new BufferManagerException(
                        "Aucune frame disponible : toutes les pages sont épinglées (pinCount > 0).");
            }
            Frame victim = frames.get(victimId);
            if (victim.dirty) {
                diskManager.WritePage(victimId, victim.buffer);
                victim.dirty = false;
            }
            frames.remove(victimId);
            accessOrder.remove(victimId);
        }

        ByteBuffer data = ByteBuffer.allocate(pageSize);
        diskManager.ReadPage(pageId, data);

        Frame newFrame = new Frame();
        newFrame.buffer = data;
        newFrame.pinCount = 1;
        newFrame.dirty = false;

        frames.put(pageId, newFrame);

        return newFrame.buffer;
    }

        private void checkInit() throws BufferManagerException {
        if (!initialized) {
            throw new BufferManagerException("Le BufferManager n'a pas été initialisé (init).");
        }
    }

    private void touch(IPageId pageId, Frame frame) {
        accessCounter++;
        frame.lastAccess = accessCounter;
        accessOrder.remove(pageId);
        accessOrder.addFirst(pageId);
    }

    private IPageId chooseVictim() {
        if (policy == ReplacementPolicy.LRU) {
            Iterator<IPageId> it = accessOrder.descendingIterator();
            while (it.hasNext()) {
                IPageId id = it.next();
                if (frames.get(id).pinCount == 0) {
                    return id;
                }
            }
        } else {
            Iterator<IPageId> it = accessOrder.iterator();
            while (it.hasNext()) {
                IPageId id = it.next();
                if (frames.get(id).pinCount == 0) {
                    return id;
                }
            }
        }
        return null;
    }
    
    @Override
    public void freePage(IPageId pageId, boolean valDirty) throws DBMSException {
        checkInit();
        if (pageId == null) {
            throw new BufferManagerException("L'identifiant de page ne doit pas être nul.");
        }

        Frame frame = frames.get(pageId);
        if (frame == null) {
            throw new BufferManagerException(
                    "Impossible de libérer une page absente du pool : " + pageId);
        }
        
        if (frame.pinCount <= 0) {
            throw new BufferManagerException(
                    "freePage appelé trop de fois : pinCount déjà à 0 pour " + pageId);
        }

        if (valDirty) {
            frame.dirty = true;
        }

        frame.pinCount--;
        if (frame.pinCount == 0) {
            touch(pageId, frame);
        }
    }

    @Override
    public void setPolicy(ReplacementPolicy policy) throws DBMSException {
    	checkInit();
    	if (policy == null) {
    		throw new BufferManagerException("La politique de remplacement ne doit pas être nulle ! (setPolicy)");
    	}
    	this.policy = policy;
    }
    
    @Override
    public void saveBuffers() throws DBMSException {
    	checkInit();
    	
    	for (var elem : frames.entrySet()) {
    		Frame frame = elem.getValue();
    		
    		if (frame.dirty) {
    			ByteBuffer data = frame.buffer.duplicate();
    			data.clear();
    			diskManager.WritePage(elem.getKey(), data);
    			frame.dirty = false;
    		}
    	}
    }

    @Override
    public int getPinCount(IPageId pageId) throws DBMSException {
    	checkInit();
        Frame fr = frames.get(pageId);
        if (fr == null) {
        	throw new BufferManagerException("Page absente du buffer : " + pageId);	
        }
        return fr.pinCount;
    }

    @Override
    public boolean getDirtyFlag(IPageId pageId) throws DBMSException {
    	checkInit();
    	Frame fr = frames.get(pageId);
    	if (fr == null) {
        	throw new BufferManagerException("Page absente du buffer : " + pageId);	
        }
    	
        return fr.dirty;
    }
}
