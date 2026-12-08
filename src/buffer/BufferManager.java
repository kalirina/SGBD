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

    void saveBuffers() throws DBMSException {
        // to do
    }

    int getPinCount(IPageId pageId) throws DBMSException {
        // to do
        return 0;
    }

    boolean getDirtyFlag(IPageId pageId) throws DBMSException {
        // to do
        return false;
    }
}
