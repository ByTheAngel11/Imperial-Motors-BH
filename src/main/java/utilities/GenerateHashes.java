package utilities;

public class GenerateHashes {
    public static void main(String[] args) {
        String adminHash    = PasswordUtiities.hashPassword("admin123");
        String vendedorHash = PasswordUtiities.hashPassword("vendedor123");

        System.out.println("admin123    -> " + adminHash);
        System.out.println("vendedor123 -> " + vendedorHash);
    }
}// Simulated commit #16 - 2026-05-28T13:57:50.5223666-06:00
// Simulated commit #17 - 2026-05-28T13:57:50.6553652-06:00
// Simulated commit #18 - 2026-05-28T13:57:50.8003656-06:00
// Simulated commit #19 - 2026-05-28T13:57:50.9363708-06:00
// Simulated commit #20 - 2026-05-28T13:57:51.0629882-06:00
// fix(security): strengthen salt generation - simulated change on 2026-05-20T14:03:39 by Mariana Gutierrez
