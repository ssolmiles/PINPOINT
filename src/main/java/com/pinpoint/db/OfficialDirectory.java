package com.pinpoint.db;

import com.pinpoint.config.AppConfig;
import com.pinpoint.model.Official;
import com.pinpoint.model.Role;
import com.pinpoint.model.User;
import com.pinpoint.service.AuthService;
import com.pinpoint.service.Places;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The officials who fix reported hazards: one captain for each of the 27 barangays of San Pedro and the
 * city offices. Runs on every start-up and only adds what is missing, so an existing database gains the
 * captains and their sign-in accounts without losing data. Accounts use "official.password" from the config.
 */
public final class OfficialDirectory {
    public static final String DOMAIN = "@pinpoint.local";

    /** name, position, description, Filipino description, email name. */
    private static final String[][] OFFICES = {
            {"Mayor · San Pedro", "Office of the City Mayor", "City-wide roads and drainage response.",
                    "Pagtugon sa mga kalsada at drainage sa buong lungsod.", "mayor"},
            {"City Engineering Office", "City of San Pedro", "Road, sidewalk and drainage repairs.",
                    "Pagkukumpuni ng kalsada, bangketa at drainage.", "engineering"},
            {"City Environment Office", "City of San Pedro", "Waste collection and clean-up.",
                    "Pangongolekta ng basura at paglilinis.", "environment"},
            {"City Disaster Risk Office", "CDRRMO San Pedro", "Flooding and disaster response.",
                    "Pagtugon sa baha at sakuna.", "cdrrmo"},
    };

    private OfficialDirectory() { }

    /** "Santo Niño" becomes "santonino", "G.S.I.S." becomes "gsis". */
    public static String slug(String barangay) {
        String plain = Normalizer.normalize(barangay, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    public static String captainEmail(String barangay) {
        return "captain." + slug(barangay) + DOMAIN;
    }

    /** Every official's sign-in email, captains first in barangay order, then the offices (for the README and logs). */
    public static List<String> emails() {
        List<String> out = new ArrayList<>();
        for (String b : Places.BARANGAYS) out.add(captainEmail(b));
        for (String[] o : OFFICES) out.add(o[4] + DOMAIN);
        return out;
    }

    public static void ensure(Database db, AuthService auth, AppConfig config) {
        int added = 0;
        for (String b : Places.BARANGAYS) {
            Official o = db.captainOf(b).orElseGet(() -> db.officials.stream()
                    .filter(x -> x.name.equalsIgnoreCase("Captain · " + b)).findFirst().orElse(null));
            if (o == null) {
                o = add(db, "Captain · " + b, "Barangay " + b, "Barangay roads, sidewalks and neighborhood safety.",
                        "Mga kalsada, bangketa at kaligtasan sa barangay.");
            }
            o.barangay = b;
            added += account(db, auth, o, captainEmail(b), config.officialPassword);
        }
        for (String[] spec : OFFICES) {
            Official o = db.officials.stream().filter(x -> x.name.equalsIgnoreCase(spec[0])).findFirst()
                    .orElseGet(() -> add(db, spec[0], spec[1], spec[2], spec[3]));
            added += account(db, auth, o, spec[4] + DOMAIN, config.officialPassword);
        }
        db.save();
        if (added > 0) {
            System.out.println("[seed] Created " + added + " official accounts (captain.<barangay>" + DOMAIN
                    + ", mayor/engineering/environment/cdrrmo" + DOMAIN + ") with the password in official.password."
                    + " Change it before a real pilot.");
        }
    }

    private static Official add(Database db, String name, String position, String description, String descriptionFil) {
        Official o = new Official();
        o.id = db.newOfficialId();
        o.name = name;
        o.position = position;
        o.description = description;
        o.descriptionFil = descriptionFil;
        db.officials.add(o);
        return o;
    }

    /** Creates the official's sign-in account when there is none. Returns 1 when one was added. */
    private static int account(Database db, AuthService auth, Official o, String email, String password) {
        if (db.accountOf(o.id).isPresent()) return 0;
        User existing = db.userByEmail(email).orElse(null);
        if (existing != null) {
            // An address already in use by another kind of account is left alone.
            if (existing.role != Role.OFFICIAL) return 0;
            existing.officialId = o.id;
            return 0;
        }
        User u = auth.createUser(o.name, email, o.barangay == null ? o.position : Places.compose("Barangay Hall", o.barangay),
                password, Role.OFFICIAL);
        u.officialId = o.id;
        return 1;
    }
}
