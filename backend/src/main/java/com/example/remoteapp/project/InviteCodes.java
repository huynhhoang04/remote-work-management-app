package com.example.remoteapp.project;
import java.security.SecureRandom;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
public final class InviteCodes {
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final String ALPHABET="ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private InviteCodes() { }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public static String next() {
        StringBuilder code=new StringBuilder(12);
        for(int i=0;i<12;i++) code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return code.toString();
    }
}
