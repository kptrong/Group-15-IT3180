package vn.edu.hust.it3180.bluemoon.web;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import static vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService.*;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({MaintenanceController.class, WorkspaceController.class, PublicAccountController.class, PersonalAccountController.class})
@Import(SecurityConfiguration.class)
class MaintenanceControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean MaintenanceService maintenance;
    @MockitoBean vn.edu.hust.it3180.bluemoon.resident.ResidentFeedback feedback;
    @MockitoBean AccountService accounts;
    @MockitoBean PaymentSlips slips;
    private static final AccountIdentity ADMIN = identity(1, AccountIdentity.Role.CAP_TAI_KHOAN);
    private static final AccountIdentity OPERATOR = identity(2, AccountIdentity.Role.NGHIEP_VU);
    private static final AccountIdentity TECH = identity(3, AccountIdentity.Role.KY_THUAT_VIEN);
    private static final AccountIdentity RESIDENT = identity(4, AccountIdentity.Role.RESIDENT);
    private final LocalDateTime time = LocalDateTime.of(2026,12,28,8,0);
    private final Device device = new Device(1,"TB-TM-01","Thang máy số 1","Thang máy","Sảnh A",LocalDate.of(2026,1,1),"",DeviceStatus.DANG_HOAT_DONG,0);
    private final Job job = new Job(8,1L,"TB-TM-01","Thang máy số 1","Sảnh A","Kiểm tra cảm biến",time,time.plusHours(2),3L,"KT01","",JobStatus.DA_PHAN_CONG,null,null,null,null,0,null);

    @BeforeEach
    void defaults() throws Exception {
        when(maintenance.now()).thenReturn(time);
        when(maintenance.devices(any(), anyString(), anyString(), any())).thenReturn(List.of(device));
        when(maintenance.technicians(any())).thenReturn(List.of(new Technician(3,"KT01","kt01")));
        when(maintenance.jobs(any(), any())).thenReturn(List.of(job));
        when(maintenance.deviceDetail(any(), eq(1L))).thenReturn(new DeviceDetail(device,List.of(job),List.of(job)));
        when(maintenance.jobDetail(any(), eq(8L))).thenReturn(new JobDetail(job,List.of(
                new Event(1,"TAO_LICH",null,JobStatus.DA_PHAN_CONG,"Giao KT01", "Ban quản lý", time))));
    }
    @Test
    void enforcesBothGetAndPostRolesAndCsrf() throws Exception {
        mvc.perform(get("/thiet-bi")).andExpect(redirectedUrlPattern("**/dang-nhap"));
        for (var actor : List.of(ADMIN, RESIDENT, TECH)) {
            for (String path : new String[]{"/thiet-bi","/thiet-bi/them","/thiet-bi/1","/thiet-bi/cong-viec","/thiet-bi/lich-bao-tri","/thiet-bi/cong-viec/8"})
                mvc.perform(get(path).with(as(actor))).andExpect(status().isForbidden());
            for (String path : new String[]{"/thiet-bi","/thiet-bi/1/sua","/thiet-bi/1/ngung-su-dung","/thiet-bi/cong-viec","/thiet-bi/cong-viec/8/sua","/thiet-bi/cong-viec/8/huy"})
                mvc.perform(post(path).with(as(actor)).with(csrf())).andExpect(status().isForbidden());
        }
        for (var actor : List.of(ADMIN, OPERATOR, RESIDENT)) {
            mvc.perform(get("/ky-thuat/cong-viec").with(as(actor))).andExpect(status().isForbidden());
            mvc.perform(post("/ky-thuat/cong-viec/8/bat-dau").with(as(actor)).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(post("/ky-thuat/cong-viec/8/hoan-thanh").with(as(actor)).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(post("/thiet-bi").with(as(OPERATOR))).andExpect(status().isForbidden());
        mvc.perform(post("/ky-thuat/cong-viec/8/bat-dau").with(as(TECH))).andExpect(status().isForbidden());
        mvc.perform(post("/ky-thuat/cong-viec/8/hoan-thanh").with(as(TECH))).andExpect(status().isForbidden());
        verifyNoInteractions(maintenance);
    }
    @Test
    void rendersEquipmentListsFormsDetailsAndBothWorkViews() throws Exception {
        for (String path : new String[]{"/thiet-bi","/thiet-bi/them","/thiet-bi/1","/thiet-bi/1/sua",
                    "/thiet-bi/lich-bao-tri","/thiet-bi/cong-viec","/thiet-bi/cong-viec/them","/thiet-bi/cong-viec/8","/thiet-bi/cong-viec/8/sua"})
            mvc.perform(get(path).with(as(OPERATOR))).andExpect(status().isOk()).andExpect(content().string(containsString("Thiết bị")));
        mvc.perform(get("/ky-thuat/cong-viec/8").with(as(TECH))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Xác nhận đang làm việc")))
                .andExpect(content().string(not(containsString("Hủy công việc"))))
                .andExpect(content().string(not(containsString("Đổi lịch / Phân công"))));
        mvc.perform(get("/ky-thuat/thiet-bi/1").with(as(TECH))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Ngừng sử dụng</button>"))));
    }

    @Test
    void showsTechnicianActionsAndManagerProgressInJobLists() throws Exception {
        var ongoing = new Job(9, 1L, "TB-TM-01", "Thang máy số 1", "Sảnh A", "Kiểm tra cửa", time,
                time.plusHours(2), 3L, "KT01", "", JobStatus.DANG_THUC_HIEN, time, null, null, null, 1, null);
        var completed = new Job(10, 1L, "TB-TM-01", "Thang máy số 1", "Sảnh A", "Kiểm tra cảm biến", time,
                time.plusHours(1), 3L, "KT01", "", JobStatus.HOAN_THANH, time, time.plusHours(1),
                "Cảm biến hoạt động", null, 2, null);
        when(maintenance.jobs(any(), any())).thenReturn(List.of(job, ongoing, completed));
        when(maintenance.jobDetail(TECH, 9L)).thenReturn(new JobDetail(ongoing, List.of()));

        mvc.perform(get("/ky-thuat/cong-viec").with(as(TECH))).andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/ky-thuat/cong-viec/8/bat-dau\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("href=\"/ky-thuat/cong-viec/9#hoan-thanh\"")))
                .andExpect(content().string(not(containsString("/cong-viec/10/bat-dau"))))
                .andExpect(content().string(not(containsString("/cong-viec/10#hoan-thanh"))));
        mvc.perform(get("/ky-thuat/cong-viec/9").with(as(TECH))).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"hoan-thanh\"")))
                .andExpect(content().string(containsString("action=\"/ky-thuat/cong-viec/9/hoan-thanh\"")))
                .andExpect(content().string(containsString("name=\"result\"")));

        mvc.perform(get("/thiet-bi/cong-viec").with(as(OPERATOR))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đang thực hiện")))
                .andExpect(content().string(containsString("Hoàn thành")))
                .andExpect(content().string(containsString("Bắt đầu 28/12/2026 08:00")))
                .andExpect(content().string(containsString("Kết thúc 28/12/2026 09:00")))
                .andExpect(content().string(not(containsString("/bat-dau"))))
                .andExpect(content().string(not(containsString("#hoan-thanh"))));
    }

    @Test
    void invalidDatesRenderTheFormAndRetainInputWithoutCallingMutation() throws Exception {
        mvc.perform(post("/thiet-bi").with(as(OPERATOR)).with(csrf()).param("code","TB-TM-01").param("name","Thang máy")
                        .param("type","Thang máy").param("location","Sảnh A").param("commissioned","2026-02-30"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Ngày không hợp lệ")))
                .andExpect(content().string(containsString("value=\"TB-TM-01\"")));
        verify(maintenance,never()).createDevice(any(),any());
        mvc.perform(post("/thiet-bi/cong-viec").with(as(OPERATOR)).with(csrf()).param("deviceId","1")
                        .param("description","Giữ nội dung").param("start","bad").param("end","2026-12-28T10:00"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Ngày giờ không hợp lệ")))
                .andExpect(content().string(containsString("Giữ nội dung")));
        verify(maintenance,never()).createJob(any(),any());
    }
    @Test
    void takesActorFromSessionAndMapsStaleAssignmentTo404() throws Exception {
        mvc.perform(post("/ky-thuat/cong-viec/8/bat-dau").with(as(TECH)).with(csrf())
                        .param("version","0").param("actorId","1").param("technicianId","1"))
                .andExpect(redirectedUrl("/ky-thuat/cong-viec/8"));
        verify(maintenance).start(TECH,8,0);
        doThrow(new NotFound()).when(maintenance).complete(TECH,8,0,"Kết quả");
        mvc.perform(post("/ky-thuat/cong-viec/8/hoan-thanh").with(as(TECH)).with(csrf())
                        .param("version","0").param("result","Kết quả")).andExpect(status().isNotFound());
    }
    @Test
    void technicianUsesExistingLoginProfileAndAccountIssuingFlows() throws Exception {
        when(accounts.authenticate("kt01","fixture-password")).thenReturn(Optional.of(TECH));
        mvc.perform(post("/dang-nhap").with(csrf()).param("username","kt01").param("password","fixture-password"))
                .andExpect(redirectedUrl("/ky-thuat/cong-viec"));
        when(accounts.pendingRequests(OPERATOR)).thenReturn(List.of(new AccountService.PendingRequest(9,"kt02","KT02","kt02@example.test",null,"KY_THUAT_VIEN")));
        when(accounts.approveTechnician(OPERATOR,9,"kt02")).thenReturn("activation-fixture");
        mvc.perform(post("/cu-tru/tai-khoan-cu-dan/9/duyet-ky-thuat-vien").param("username","kt02").with(as(OPERATOR)).with(csrf()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("activation-fixture")));
        verify(accounts).approveTechnician(OPERATOR,9,"kt02");
        mvc.perform(post("/cu-tru/tai-khoan-cu-dan/9/duyet-ky-thuat-vien").with(as(ADMIN)).with(csrf())).andExpect(status().isForbidden());
        when(accounts.profile(TECH)).thenReturn(new AccountService.Profile("kt01","KT01","kt01@example.test",null));
        mvc.perform(get("/ca-nhan").with(as(TECH))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Công việc của tôi")))
                .andExpect(content().string(not(containsString("href=\"/thu-phi\""))));
        mvc.perform(post("/ca-nhan/doi-mat-khau").with(as(TECH)).with(csrf()).param("currentPassword","fixture-password")
                        .param("newPassword","new-fixture-password").param("confirmation","new-fixture-password"))
                .andExpect(redirectedUrl("/ca-nhan"));
        verify(accounts).changePassword(TECH,"fixture-password","new-fixture-password","new-fixture-password");
    }
    private static AccountIdentity identity(long id, AccountIdentity.Role role) { return new AccountIdentity(id,"fixture","Tài khoản thử",role); }
    private static RequestPostProcessor as(AccountIdentity actor) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(actor,null,List.of(new SimpleGrantedAuthority("ROLE_"+actor.role()))));
    }
}
