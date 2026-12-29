package vn.edu.hust.it3180.bluemoon.web;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Objects;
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
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"bluemoon.schedule.monthly.enabled=false", "bluemoon.schedule.annual.enabled=false"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "TV03_DAY2_TEST_DB_URL", matches = "jdbc:mysql:.*")
class HouseholdDayTwoTest {
    private static final String RESIDENTS = "/cu-tru/nhan-khau";
    private static final String APARTMENTS = "/cu-tru/can-ho";
    private static final String HOUSEHOLDS = "/cu-tru/ho-khau";
    private static final String LOOKUP = "/api/cu-tru/nhan-khau";
    private static final String RESIDENT_NAME = "Phạm Ngọc Mai";
    private static final String IDENTITY = "990000000004";
    private static final LocalDate AS_OF = LocalDate.of(2026, 12, 1);
    private static final LocalDate START = AS_OF.minusDays(1);

    @TestBean(name = "dataSource", enforceOverride = true)
    DataSource dataSource;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired HouseholdService households;

    static DataSource dataSource() {
        var flyway = Flyway.configure().dataSource(System.getenv("TV03_DAY2_TEST_DB_URL"),
                System.getenv("TV03_DAY2_TEST_DB_USER"), System.getenv("TV03_DAY2_TEST_DB_PASSWORD")).load();
        flyway.migrate();
        return flyway.getConfiguration().getDataSource();
    }

    @Test
    void storedResidentBecomesHeadAndTheSameHouseholdProducesTheMonthlyFee() throws Exception {
        String username = "tv03_day2";
        String password = UUID.randomUUID().toString();
        createOperator(username, password);
        var session = signIn(username, password);
        String residentLocation = mvc.perform(post(RESIDENTS).session(session).with(csrf())
                        .param("name", RESIDENT_NAME).param("identityNumber", IDENTITY).param("birthDate", "1988-06-15"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        // Use a fresh authenticated session to look up the saved resident through the same API as the picker.
        session = signIn(username, password);
        String matches = mvc.perform(get(LOOKUP).session(session).param("q", IDENTITY))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var residents = json.readTree(matches);
        assertThat(residents).hasSize(1);
        var resident = residents.get(0);
        long residentId = resident.required("id").asLong();
        assertThat(residentLocation).isEqualTo(RESIDENTS + "?daTao=" + residentId);
        assertThat(resident.required("label").asText()).contains(RESIDENT_NAME, IDENTITY);
        mvc.perform(get(LOOKUP + "/" + residentId).session(session))
                .andExpect(status().isOk()).andExpect(content().string(containsString(IDENTITY)));

        String apartmentLocation = mvc.perform(post(APARTMENTS).session(session).with(csrf())
                        .param("code", "302").param("floor", "3").param("area", "75.00").param("start", START.toString()))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        long apartmentId = idFrom(apartmentLocation, APARTMENTS);
        mvc.perform(get(HOUSEHOLDS + "/them").session(session))
                .andExpect(status().isOk()).andExpect(content().string(containsString("data-url=\"" + LOOKUP + "\"")));

        mvc.perform(post(HOUSEHOLDS).session(session).with(csrf()).param("code", "BM-H01")
                        .param("apartmentId", Long.toString(apartmentId)).param("start", START.toString()))
                .andExpect(redirectedUrl(HOUSEHOLDS + "/them")).andExpect(flash().attributeExists("error"));
        // An invalid audit actor makes the last write fail, after the household, member and occupancy writes.
        assertThatThrownBy(() -> households.createHousehold("BM-H01", apartmentId, residentId, START, null, 0))
                .isInstanceOf(SQLException.class);
        assertThat(households.households()).isEmpty();
        assertThat(households.apartmentDetail(apartmentId).occupancy()).isEmpty();

        String householdLocation = mvc.perform(post(HOUSEHOLDS).session(session).with(csrf()).param("code", "BM-H01")
                        .param("apartmentId", Long.toString(apartmentId)).param("headId", Long.toString(residentId))
                        .param("start", START.toString()))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        long householdId = idFrom(householdLocation, HOUSEHOLDS);
        mvc.perform(get(HOUSEHOLDS + "/" + householdId).session(session).param("asOf", AS_OF.toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString(RESIDENT_NAME)))
                .andExpect(content().string(containsString("75.00 m²"))).andExpect(content().string(containsString("302")));

        assertThat(households.billingResidences(START.minusDays(1))).isEmpty();
        var snapshot = households.billingResidences(AS_OF);
        assertThat(snapshot).hasSize(1);
        var home = snapshot.get(0);
        assertThat(home.householdId()).isEqualTo(householdId);
        assertThat(home.apartmentId()).isEqualTo(apartmentId);
        assertThat(home.householdCode()).isEqualTo("BM-H01");
        assertThat(home.apartmentCode()).isEqualTo("302");
        assertThat(home.area()).isEqualByComparingTo("75.00");
        assertThat(home.memberCount()).isEqualTo(1);
        assertThat(home.start()).isEqualTo(START);
        assertThat(home.end()).isNull();
        assertThat(households.householdDetail(householdId, AS_OF).members()).singleElement().satisfies(member -> {
            assertThat(member.head()).isTrue();
            assertThat(member.residentId()).isEqualTo(residentId);
        });

        mvc.perform(post("/khoan-thu/thiet-lap/don-gia").session(session).with(csrf())
                        .param("code", "QL").param("amount", "7000").param("start", START.toString()))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("rateSuccess"));
        mvc.perform(post("/khoan-thu/thiet-lap/ky-thu").session(session).with(csrf()).param("periodMonth", "2026-12"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("periodSuccess"));
        mvc.perform(post("/khoan-thu/sinh-phieu").session(session).with(csrf())
                        .param("month", "2026-12").param("feeCode", "QL"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tạo mới 1")))
                .andExpect(content().string(containsString("Đã có 0")))
                .andExpect(content().string(containsString("525000")));
        long slipId = verifySlip(home);
        mvc.perform(post("/khoan-thu/sinh-phieu").session(session).with(csrf())
                        .param("month", "2026-12").param("feeCode", "QL"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tạo mới 0")))
                .andExpect(content().string(containsString("Đã có 1")));
        assertThat(verifySlip(home)).isEqualTo(slipId);
        System.out.printf("TV03 Day 2 | resident=%d household=%d apartment=%d occupancy=%d from=%s asOf=%s "
                        + "area=%s members=%d rate=7000 slip=%d amount=525000 replay=DA_CO rollback=OK%n",
                residentId, householdId, apartmentId, home.occupancyId(), home.start(), AS_OF, home.area(),
                home.memberCount(), slipId);
    }

    private long verifySlip(HouseholdService.BillingResidence home) throws Exception {
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement("""
                SELECT p.id, p.khoang_o_id, p.ngay_xet, p.so_tien_goc, p.can_cu_goc, p.trang_thai
                FROM phieu_thu p
                JOIN ky_thu k ON k.id = p.ky_thu_id
                JOIN loai_khoan_thu f ON f.id = p.loai_khoan_thu_id
                WHERE p.ho_khau_id = ? AND k.loai_ky = 'THANG' AND k.nam = 2026 AND k.thang = 12 AND f.ma_loai = 'QL'
                """)) {
            statement.setLong(1, home.householdId());
            try (ResultSet rows = statement.executeQuery()) {
                assertThat(rows.next()).isTrue();
                long id = rows.getLong("id");
                assertThat(rows.getLong("khoang_o_id")).isEqualTo(home.occupancyId());
                assertThat(rows.getObject("ngay_xet", LocalDate.class)).isEqualTo(AS_OF);
                assertThat(rows.getBigDecimal("so_tien_goc")).isEqualByComparingTo("525000");
                assertThat(rows.getString("trang_thai")).isEqualTo("CHUA_THU");
                var basis = json.readTree(rows.getString("can_cu_goc"));
                assertThat(basis.required("ma_can").asText()).isEqualTo("302");
                assertThat(basis.required("dien_tich_m2").decimalValue()).isEqualByComparingTo("75.00");
                assertThat(basis.required("don_gia_vnd_m2").decimalValue()).isEqualByComparingTo("7000");
                assertThat(rows.next()).isFalse();
                return id;
            }
        }
    }

    private void createOperator(String username, String password) throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement("""
                INSERT INTO tai_khoan (ten_dang_nhap, mat_khau_bam, quyen, trang_thai, ho_ten, tao_luc)
                VALUES (?, ?, 'NGHIEP_VU', 'HOAT_DONG', 'TV03 kiểm thử', UTC_TIMESTAMP(3))
                """)) {
            statement.setString(1, username);
            statement.setString(2, new BCryptPasswordEncoder().encode(password));
            statement.executeUpdate();
        }
    }

    private MockHttpSession signIn(String username, String password) throws Exception {
        var result = mvc.perform(post("/dang-nhap").with(csrf()).param("username", username).param("password", password))
                .andExpect(redirectedUrl("/")).andReturn();
        return (MockHttpSession) Objects.requireNonNull(result.getRequest().getSession(false));
    }

    private static long idFrom(String location, String prefix) {
        assertThat(location).startsWith(prefix + "/");
        return Long.parseLong(location.substring(prefix.length() + 1).split("\\?", 2)[0]);
    }
}
