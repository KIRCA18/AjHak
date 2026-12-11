package mk.ajhak.zdravje.api;

import java.util.List;
import java.util.Map;

public record PatientProfile(String id, String fullName, String sex, String dateOfBirth, int age, String city,
                             int heightCm, Doctor primaryDoctor, List<Fact> facts, List<Lab> labs,
                             Map<String, Object> limits, List<Device> devices) {
    public record Doctor(String name, String practice, String phone) {}
    public record Device(String id, String kind, String label, String since) {}
}
