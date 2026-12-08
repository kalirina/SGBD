package disque;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;

import page.IPageId;
import page.PageId;

public class DiskManager implements IDiskManager {

    private static final String CONFIG_FILE = "dm_config.txt";
    private static final String DATA_FILE = "disk.dat";

    private boolean initialized = false;
    private File dmDir = null;
    private int pageSize = -1;
    private int pageCount = 0;
    private final Deque<Integer> freePages = new ArrayDeque<>();

    public DiskManager() {
    }

    @Override
    public void Init(String dmDir, int pageSize) throws DiskManagerException {
        
        if (initialized) {
            throw new DiskManagerException("Init a déjà été appelé sur ce DiskManager.");
        }
        if (dmDir == null || dmDir.isEmpty()) {
            throw new DiskManagerException("Le dossier de travail ne doit pas être vide.");
        }
        if (pageSize <= 0) {
            throw new DiskManagerException("Taille de page invalide : " + pageSize);
        }

        File dir = new File(dmDir);
        if (!dir.exists()) {
            if (!dir.mkdirs()) {
                throw new DiskManagerException("Impossible de créer le dossier : " + dmDir);
            }
        } else if (!dir.isDirectory()) {
            throw new DiskManagerException("Le chemin n'est pas un dossier : " + dmDir);
        }


        this.dmDir = dir;
        this.pageSize = pageSize;
        this.pageCount = 0;
        this.freePages.clear();

        File config = new File(dir, CONFIG_FILE);
        if (config.exists()) {
            loadConfig(config);
            if (this.pageSize != pageSize) {
                throw new DiskManagerException(
                    "pageSize incompatible : dossier = " + this.pageSize
                    + ", demandé = " + pageSize);
            }
        }

        initialized = true;
    }

    @Override
    public void Save() throws DiskManagerException {
        checkInit();
        File config = new File(dmDir, CONFIG_FILE);
        try (PrintWriter out = new PrintWriter(
                new OutputStreamWriter(new FileOutputStream(config), StandardCharsets.UTF_8))) {
            out.println(pageSize);
            out.println(pageCount);
            
            out.println(freePages.size());
            for (Integer p : freePages) {
                out.println(p);
            }
        } catch (IOException e) {
            throw new DiskManagerException("Impossible de sauvegarder la configuration.", e);
        }
    }

    @Override
    public IPageId AllocPage() throws DiskManagerException {
        checkInit();
        int index;
        if (!freePages.isEmpty()) {
            index = freePages.pollFirst();
        } else {
            index = pageCount;
            pageCount++;
        }
        return new PageId(index);
    }

    @Override
    public void DeallocPage(IPageId ipid) throws DiskManagerException {
        checkInit();
        int index = checkPageId(ipid);
        if (freePages.contains(index)) {
            throw new DiskManagerException("La page " + index + " est déjà désallouée.");
        }
        freePages.addLast(index);
    }


    @Override
    public void ReadPage(IPageId ipid, ByteBuffer buffer) throws DiskManagerException {
        int index = checkPageId(ipid);
        if (buffer == null || buffer.capacity() < pageSize) {
            throw new DiskManagerException("Buffer trop petit : " 
                + (buffer == null ? "null" : buffer.capacity()) + " < " + pageSize);
        }
        byte[] data = new byte[pageSize];
        try (RandomAccessFile raf = openDataFile("r")) {
            raf.seek((long) index * pageSize);
            raf.read(data);
        } catch (IOException e) {
            throw new DiskManagerException("Erreur de lecture de la page " + index, e);
        }
        buffer.clear();
        buffer.put(data);
        buffer.flip(); 
    }

    @Override
    public void WritePage(IPageId ipid, ByteBuffer buffer) throws DiskManagerException {
        int index = checkPageId(ipid);
        if (buffer == null || buffer.capacity() < pageSize) {
            throw new DiskManagerException(
            "Buffer trop petit : capacité "
            + (buffer == null ? "null" : buffer.capacity()) + " < " + pageSize + " octets.");
        }
        byte[] data = new byte[pageSize];
        buffer.clear();
        buffer.get(data);

        try (RandomAccessFile raf = openDataFile("rw")) {
            raf.seek((long) index * pageSize);
            raf.write(data);
        } catch (IOException e) {
            throw new DiskManagerException("Erreur d'écriture de la page " + index, e);
        }
    }

    @Override
    public int GetActivePageCount() {
        return pageCount - freePages.size();
    }

    @Override
    public int GetPageSize() {
        return pageSize;
    }

    private void checkInit() throws DiskManagerException {
        if (!initialized) {
            throw new DiskManagerException("DiskManager non initialisé : appelez Init() d'abord.");
        }
    }

    private int checkPageId(IPageId ipid) throws DiskManagerException {
        checkInit();
        int index = pageIndex(ipid);
        if (index < 0 || index >= pageCount) {
            throw new DiskManagerException("Numéro de page invalide : " + index);
        }
        if (freePages.contains(index)) {
            throw new DiskManagerException("La page " + index + " est désallouée.");
        }
        return index;
    }

    private int pageIndex(IPageId ipid) throws DiskManagerException {
        if (!(ipid instanceof PageId)) {
            throw new DiskManagerException(
                "IPageId non supporté : " + (ipid == null ? "null" : ipid.getClass()));
        }
        return ((PageId) ipid).getIndex();
    }

    private RandomAccessFile openDataFile(String mode) throws DiskManagerException {
        try {
            File f = new File(dmDir, DATA_FILE);
            if (!f.exists()) {
                f.createNewFile();
            }
            return new RandomAccessFile(f, mode);
        } catch (IOException e) {
            throw new DiskManagerException("Impossible d'ouvrir " + DATA_FILE, e);
        }
    }

    private void loadConfig(File config) throws DiskManagerException {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(new FileInputStream(config), StandardCharsets.UTF_8))) {
            int savedPageSize = Integer.parseInt(in.readLine().trim());
            int savedPageCount = Integer.parseInt(in.readLine().trim());
            int freeCount = Integer.parseInt(in.readLine().trim());
            for (int i = 0; i < freeCount; i++) {
                freePages.addLast(Integer.parseInt(in.readLine().trim()));
            }
            if (savedPageSize <= 0 || savedPageCount < 0 || freeCount < 0
                    || freeCount > savedPageCount) {
                throw new DiskManagerException("Fichier de configuration corrompu.");
            }
            this.pageSize = savedPageSize;
            this.pageCount = savedPageCount;
        } catch (Exception e) {
            throw new DiskManagerException("Erreur au chargement de la configuration.", e);
        }
    }
}