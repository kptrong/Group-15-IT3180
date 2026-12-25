package vn.edu.hust.it3180.bluemoon.billing;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"bluemoon.schedule.monthly.enabled=false", "bluemoon.schedule.annual.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@EnabledIfEnvironmentVariable(named = "TV03_DAY5_TEST_DB_URL", matches = "jdbc:mysql:.*")
class HouseholdDayFiveDatabaseTest {
    private static final String MONTH = "2026-12";
    private static final String AS_OF = "2026-12-01";
    private static final String START = "2026-11-20";
    private static final String BEFORE = "2026-12-31";
    private static final String CHANGE = "2027-01-01";
    private static final String RESIDENTS = "/cu-tru/nhan-khau";
    private static final String HOUSEHOLDS = "/cu-tru/ho-khau";
    private static final String APARTMENTS = "/cu-tru/can-ho";
    private static final String LOOKUP = "/api/cu-tru/ho-khau";
    private static final String SETUP = "/khoan-thu/thiet-lap";
    private static final String NOTICES = SETUP + "/thong-bao";
    private static final String PARKING = "/cu-tru/phuong-tien";
    private static final String TRANSFER_NOTICE = "B5-DIEN-HO-CU";
    private static final String TABLE_SOURCE = "B5-DIEN-1226";

    @TestBean(name = "dataSource", enforceOverride = true)
    DataSource dataSource;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired HouseholdService households;
    @Autowired ProviderNotices notices;
    @Autowired ParkingRegistrations parking;

    static DataSource dataSource() {
        var flyway = Flyway.configure().dataSource(System.getenv("TV03_DAY5_TEST_DB_URL"),
                System.getenv("TV03_DAY5_TEST_DB_USER"), System.getenv("TV03_DAY5_TEST_DB_PASSWORD")).load();
        flyway.migrate();
        return flyway.getConfiguration().getDataSource();
    }

    @Test
    void rehearsesMonthlyAndV2HandoffsAndFindsOriginalSlipAfterSameDayReplacement() throws Exception {
        assertThat(households.households()).isEmpty();
        var session = signIn();
        long v1Resident = residentId(session, "990000000001", "Nguyễn Minh An");
        long v1Apartment = createApartment(session, "302");
        long v1Household = createHousehold(session, "BM-H01", v1Apartment, v1Resident, START);
        assertResidence(session, "BM-H01", AS_OF, v1Household, v1Apartment, "302", START, null);
        assertHead(session, v1Household, "Nguyễn Minh An");
        mvc.perform(post(SETUP + "/don-gia").session(session).with(csrf())
                        .param("code", "QL").param("amount", "7000").param("start", START))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("rateSuccess"));
        long managementSlip = issued(generate(session, "QL"), "BM-H01", "QL", 525000);

        long demoHead = createResident(session, "Nguyen An B4", "990000009004");
        long demoApartment = createApartment(session, "B4-402");
        long demoHousehold = createHousehold(session, "BM-B4-A", demoApartment, demoHead, START);
        assertResidence(session, "BM-B4-A", AS_OF, demoHousehold, demoApartment, "B4-402", START, null);
        assertHead(session, demoHousehold, "Nguyen An B4");

        long electric = enterNotice(session, "DIEN", TABLE_SOURCE, "B5-CHUA-KHOP", 450000);
        assertThat(notices.findLine(electric).orElseThrow().status()).isEqualTo("CHO_DOI_CHIEU");
        matchNotice(session, electric, "BM-B4-A", demoHousehold, "B4-402");
        long water = enterNotice(session, "NUOC", "B5-NUOC-1226", "BM-B4-A", 120000);
        long internet = enterNotice(session, "NET", "B5-NET-1226", "BM-B4-A", 200000);
        registerVehicles(session, demoHousehold);
        long parkingSlip = issued(generate(session, "XE"), "BM-B4-A", "XE", 1340000);
        long waterSlip = issued(generate(session, "NUOC"), "BM-B4-A", "NUOC", 120000);
        long internetSlip = issued(generate(session, "NET"), "BM-B4-A", "NET", 200000);

        long oldHead = residentId(session, "990000000002", "Trần Thu Hà");
        long sharedApartment = createApartment(session, "B4-403");
        long oldHousehold = createHousehold(session, "BM-B5-CU", sharedApartment, oldHead, START);
        long oldNotice = enterNotice(session, "DIEN", TRANSFER_NOTICE, "BM-B5-CU", 42000);
        var electricity = generate(session, "DIEN");
        long electricSlip = issued(electricity, "BM-B4-A", "DIEN", 450000);
        long historicalSlip = issued(electricity, "BM-B5-CU", "DIEN", 42000);

        mvc.perform(post(HOUSEHOLDS + "/" + oldHousehold + "/cu-tru").session(session).with(csrf())
                        .param("date", CHANGE))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("success"));
        long newHead = createResident(session, "Phạm Ngọc Mai B5", "990000009005");
        long newHousehold = createHousehold(session, "BM-B5-MOI", sharedApartment, newHead, CHANGE);
        assertResidence(session, "BM-B5-CU", BEFORE, oldHousehold, sharedApartment, "B4-403", START, CHANGE);
        mvc.perform(get(LOOKUP).session(session).param("maHo", "BM-B5-CU").param("asOf", CHANGE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.householdId").value(oldHousehold))
                .andExpect(jsonPath("$.residence").value(nullValue()));
        assertResidence(session, "BM-B5-MOI", CHANGE, newHousehold, sharedApartment, "B4-403", CHANGE, null);
        assertApartmentHistory(session, sharedApartment, BEFORE, "BM-B5-CU");
        assertApartmentHistory(session, sharedApartment, CHANGE, "BM-B5-MOI");
        saveEvidence("phieu-ho-cu", mvc.perform(get("/thu-phi/" + historicalSlip).session(session))
                .andExpect(status().isOk()).andExpect(content().string(containsString("BM-B5-CU")))
                .andExpect(content().string(containsString(TRANSFER_NOTICE))));

        assertSourceIds(demoHousehold, parkingSlip, electric, electricSlip, water, waterSlip, internet, internetSlip,
                oldHousehold, oldNotice, historicalSlip);
        assertThat(generate(session, "DIEN").items()).allMatch(item -> item.status().equals("DA_CO"))
                .extracting(MonthlyCharges.Item::id).containsExactlyInAnyOrder(electricSlip, historicalSlip);
        System.out.printf("TV03 Buoi 5 | V1: resident=%d household=%d apartment=%d QL=%d%n",
                v1Resident, v1Household, v1Apartment, managementSlip);
        System.out.printf("TV03 Buoi 5 | V2: resident=%d household=%d apartment=%d XE=%d DIEN=%d NUOC=%d NET=%d "
                        + "sourceLines=%d,%d,%d%n", demoHead, demoHousehold, demoApartment,
                parkingSlip, electricSlip, waterSlip, internetSlip, electric, water, internet);
        System.out.printf("TV03 Buoi 5 | replacement: apartment=%d previous=%d next=%d before=%s change=%s "
                        + "oldNotice=%d oldSlip=%d%n", sharedApartment, oldHousehold, newHousehold,
                BEFORE, CHANGE, oldNotice, historicalSlip);
    }

    private MockHttpSession signIn() throws Exception {
        String password = UUID.randomUUID().toString();
        try (var connection = dataSource.getConnection()) {
            new BillingSql(connection).execute("""
                    INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,tao_luc)
                    VALUES ('tv03_day5',?,'CAP_TAI_KHOAN','HOAT_DONG','TV03 kiểm thử',UTC_TIMESTAMP(3))
                    """, new BCryptPasswordEncoder().encode(password));
        }
        return (MockHttpSession) mvc.perform(post("/dang-nhap").with(csrf())
                        .param("username", "tv03_day5").param("password", password))
                .andExpect(redirectedUrl("/")).andReturn().getRequest().getSession(false);
    }

    private long createResident(MockHttpSession session, String name, String identity) throws Exception {
        String redirect = mvc.perform(post(RESIDENTS).session(session).with(csrf())
                        .param("name", name).param("identityNumber", identity).param("birthDate", "1988-06-15"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        long id = residentId(session, identity, name);
        assertThat(redirect).isEqualTo(RESIDENTS + "?daTao=" + id);
        return id;
    }

    private long residentId(MockHttpSession session, String identity, String name) throws Exception {
        var response = mvc.perform(get("/api" + RESIDENTS).session(session).param("q", identity))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].identityNumber").value(identity))
                .andExpect(jsonPath("$[0].label", containsString(name))).andReturn().getResponse();
        var matches = json.readTree(response.getContentAsString(StandardCharsets.UTF_8));
        assertThat(matches.size()).isEqualTo(1);
        return matches.get(0).required("id").asLong();
    }

    private long createApartment(MockHttpSession session, String code) throws Exception {
        return idFrom(APARTMENTS, mvc.perform(post(APARTMENTS).session(session).with(csrf())
                .param("code", code).param("area", "75.00").param("start", START)));
    }

    private long createHousehold(MockHttpSession session, String code, long apartment, long head, String start)
            throws Exception {
        return idFrom(HOUSEHOLDS, mvc.perform(post(HOUSEHOLDS).session(session).with(csrf()).param("code", code)
                .param("apartmentId", Long.toString(apartment)).param("headId", Long.toString(head))
                .param("start", start)));
    }

    private static long idFrom(String prefix, ResultActions response) throws Exception {
        String url = response.andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(url).startsWith(prefix + "/");
        return Long.parseLong(url.substring(prefix.length() + 1).split("\\?", 2)[0]);
    }

    private void assertHead(MockHttpSession session, long id, String name) throws Exception {
        mvc.perform(get(HOUSEHOLDS + "/" + id).session(session).param("asOf", AS_OF))
                .andExpect(status().isOk()).andExpect(content().string(containsString(name)))
                .andExpect(content().string(containsString("75.00 m²")));
        var detail = households.householdDetail(id, LocalDate.parse(AS_OF));
        assertThat(detail.members()).singleElement().satisfies(member -> {
            assertThat(member.head()).isTrue();
            assertThat(member.name()).isEqualTo(name);
        });
    }

    private void assertResidence(MockHttpSession session, String code, String date, long id, long apartment,
                                 String apartmentCode, String start, String end) throws Exception {
        mvc.perform(get(LOOKUP).session(session).param("maHo", code).param("asOf", date))
                .andExpect(status().isOk()).andExpect(jsonPath("$.householdId").value(id))
                .andExpect(jsonPath("$.residence.apartmentId").value(apartment))
                .andExpect(jsonPath("$.residence.apartmentCode").value(apartmentCode))
                .andExpect(jsonPath("$.residence.area").value(75.0))
                .andExpect(jsonPath("$.residence.start").value(start))
                .andExpect(jsonPath("$.residence.end").value(end == null ? nullValue() : org.hamcrest.Matchers.is(end)));
    }

    private long enterNotice(MockHttpSession session, String service, String code, String home, long amount)
            throws Exception {
        mvc.perform(post(NOTICES).session(session).with(csrf())
                        .param("providerCode", "B4-NCC-" + service).param("serviceCode", service).param("period", MONTH)
                        .param("noticeCode", code).param("householdCode", home).param("amount", Long.toString(amount)))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("providerNoticeSuccess"));
        return notices.listNotices().stream().filter(row -> row.noticeCode().equals(code)).findFirst()
                .orElseThrow().lineId();
    }

    private void matchNotice(MockHttpSession session, long id, String code, long household, String apartment)
            throws Exception {
        String path = NOTICES + "/" + id + "/doi-chieu";
        var page = mvc.perform(get(path).session(session).param("maHo", code))
                .andExpect(status().isOk()).andExpect(content().string(containsString(apartment))).andReturn();
        var match = (HouseholdService.HouseholdAtDate) page.getModelAndView().getModel().get("householdMatch");
        assertThat(match.householdId()).isEqualTo(household);
        mvc.perform(post(path).session(session).with(csrf()).param("maHo", code)
                        .param("householdId", Long.toString(household)))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("providerNoticeSuccess"));
    }

    private void registerVehicles(MockHttpSession session, long household) throws Exception {
        long bike = parking.types().stream().filter(type -> type.code().equals("MAY")).findFirst().orElseThrow().id();
        long car = parking.types().stream().filter(type -> type.code().equals("OTO")).findFirst().orElseThrow().id();
        var vehicles = List.of(new Vehicle("29B1-000.01", bike, START), new Vehicle("29B1-000.02", bike, "2026-12-05"),
                new Vehicle("29A-000.03", car, "2026-12-10"));
        for (var vehicle : vehicles) {
            mvc.perform(post(PARKING).session(session).with(csrf()).param("plate", vehicle.plate())
                            .param("typeId", Long.toString(vehicle.type())).param("start", vehicle.start())
                            .param("householdId", Long.toString(household)))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("success"));
        }
        assertThat(parking.search(null, household, null, java.time.YearMonth.parse(MONTH)))
                .extracting(ParkingRegistrations.Registration::householdCode)
                .containsExactly("BM-B4-A", "BM-B4-A", "BM-B4-A");
    }

    private MonthlyCharges.Result generate(MockHttpSession session, String fee) throws Exception {
        return (MonthlyCharges.Result) mvc.perform(post("/khoan-thu/sinh-phieu").session(session).with(csrf())
                        .param("month", MONTH).param("feeCode", fee)).andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("result");
    }

    private static long issued(MonthlyCharges.Result result, String home, String fee, long amount) {
        var item = result.items().stream().filter(row -> row.household().equals(home) && row.fee().equals(fee))
                .findFirst().orElseThrow();
        assertThat(item.status()).isEqualTo("TAO_MOI");
        assertThat(item.amount()).isEqualByComparingTo(Long.toString(amount));
        return item.id();
    }

    private void assertApartmentHistory(MockHttpSession session, long id, String date, String occupant)
            throws Exception {
        var page = mvc.perform(get(APARTMENTS + "/" + id).session(session).param("asOf", date))
                .andExpect(status().isOk()).andExpect(content().string(containsString("BM-B5-CU")))
                .andExpect(content().string(containsString("BM-B5-MOI")));
        var current = (HouseholdService.Occupancy) page.andReturn().getModelAndView().getModel().get("occupant");
        assertThat(current.householdCode()).isEqualTo(occupant);
        saveEvidence("lich-su-can-" + date, page);
    }

    private static void saveEvidence(String filename, ResultActions page) throws Exception {
        Path directory = Files.createDirectories(Path.of("target", "tv03-day5-evidence"));
        Files.writeString(directory.resolve(filename + ".html"),
                page.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private void assertSourceIds(long home, long parkingSlip, long electric, long electricSlip, long water,
                                 long waterSlip, long internet, long internetSlip, long oldHousehold,
                                 long oldNotice, long oldSlip) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            var db = new BillingSql(connection);
            assertThat(db.rows("""
                    SELECT CONCAT(p.ho_khau_id, ':', d.ho_khau_id)
                    FROM chi_tiet_phi_gui_xe x JOIN phieu_thu p ON p.id=x.phieu_thu_id
                    JOIN dang_ky_gui_xe d ON d.id=x.dang_ky_gui_xe_id WHERE p.id=?
                    """, row -> row.getString(1), parkingSlip)).containsExactly(home + ":" + home, home + ":" + home,
                        home + ":" + home);
            assertThat(db.rows("""
                    SELECT p.id, d.id, p.ho_khau_id, d.ho_khau_id
                    FROM phieu_thu p JOIN dong_thong_bao_thu_ho d ON d.id=p.dong_thong_bao_id
                    WHERE p.id IN (?, ?, ?, ?)
                    """, row -> new NoticeLink(row.getLong(1), row.getLong(2), row.getLong(3), row.getLong(4)),
                    electricSlip, waterSlip, internetSlip, oldSlip)).containsExactlyInAnyOrder(
                    new NoticeLink(electricSlip, electric, home, home), new NoticeLink(waterSlip, water, home, home),
                    new NoticeLink(internetSlip, internet, home, home),
                    new NoticeLink(oldSlip, oldNotice, oldHousehold, oldHousehold));
        }
    }

    private record Vehicle(String plate, long type, String start) { }
    private record NoticeLink(long slip, long notice, long slipHousehold, long noticeHousehold) { }
}
