package buffer;

import java.nio.ByteBuffer;

import buffer.IBufferManager.ReplacementPolicy;
import common.DBMSException;
import disque.IDiskManager;
import page.IPageId;

public class BufferManager {
    void init(
            int pageSize,
            int bufferCount,
            ReplacementPolicy policy,
            IDiskManager diskManager
    ) throws DBMSException {
        // to do
    }

    ByteBuffer getPage(IPageId pageId) throws DBMSException {
        // to do
        return null;
    }

    void freePage(IPageId pageId, boolean valDirty) throws DBMSException {
        // to do
    }

    void setPolicy(ReplacementPolicy policy) throws DBMSException {
        // to do
    }
    
    @Override
    public void saveBuffers() throws DBMSException {
    	if (!initialized) {
    		throw new BufferManagerException("Buffer non initialisé !");
    	}
    	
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
        Frame fr = frames.get(pageId);
        if (fr == null) {
        	throw new BufferManagerException("Page absente du buffer : " + pageId);	
        }
        return fr.pinCount;
    }

    @Override
    public boolean getDirtyFlag(IPageId pageId) throws DBMSException {
    	Frame fr = frames.get(pageId);
    	if (fr == null) {
        	throw new BufferManagerException("Page absente du buffer : " + pageId);	
        }
    	
        return fr.dirty;
    }
}
