package hub.quot736.serverrack.access;

/** A block entity that belongs to a building or a company. */
public interface Owned {
    String owner();
    String label();
    String network();
    void setOwner(String owner);
    void setLabel(String label);
    void setNetwork(String network);
}
