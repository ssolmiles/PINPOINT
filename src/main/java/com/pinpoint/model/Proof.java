package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/** A photo an official sends to show a hazard is fixed. The admin approves it before the report is resolved. */
public class Proof {
    public enum Status { SUBMITTED, APPROVED, DECLINED }

    public long id;
    public long officialId;
    public long userId;          // the official's account that sent it
    public String photoFile;
    public String note;
    public long submittedAt;
    public Status status = Status.SUBMITTED;
    public long reviewedAt;
    public String reviewNote;    // why the admin did not accept it
    public boolean sample;       // seeded demo data

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "officialId", officialId, "userId", userId, "photoFile", photoFile, "note", note,
                "submittedAt", submittedAt, "status", status, "reviewedAt", reviewedAt, "reviewNote", reviewNote,
                "sample", sample);
    }

    public static Proof fromMap(Map<String, Object> m) {
        Proof p = new Proof();
        p.id = Json.lng(m, "id", 0);
        p.officialId = Json.lng(m, "officialId", 0);
        p.userId = Json.lng(m, "userId", 0);
        p.photoFile = Json.str(m, "photoFile");
        p.note = Json.str(m, "note");
        p.submittedAt = Json.lng(m, "submittedAt", 0);
        p.status = Status.valueOf(Json.str(m, "status"));
        p.reviewedAt = Json.lng(m, "reviewedAt", 0);
        p.reviewNote = Json.str(m, "reviewNote");
        p.sample = Json.bool(m, "sample", false);
        return p;
    }
}
