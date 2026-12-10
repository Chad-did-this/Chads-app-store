package checks.dns;

public final class DnsQueryFixture {
    private DnsQueryFixture() {}

    public static byte[] example() {
        return new byte[] {1, 2, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0,
            7, 'e', 'x', 'a', 'm', 'p', 'l', 'e', 3, 'c', 'o', 'm', 0, 0, 1, 0, 1};
    }

    public static byte[] root() {
        return new byte[] {1, 2, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 2, 0, 1};
    }
}
