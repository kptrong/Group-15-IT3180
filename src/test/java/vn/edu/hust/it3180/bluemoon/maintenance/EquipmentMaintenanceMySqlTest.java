package vn.edu.hust.it3180.bluemoon.maintenance;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.*;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import vn.edu.hust.it3180.bluemoon.resident.ResidentFeedback;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.edu.hust.it3180.bluemoon.account.*;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.web.*;
import static vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService.*;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named="EQUIPMENT_TEST_DB_URL", matches="jdbc:mysql:.*")
@SpringBootTest(classes=EquipmentMaintenanceMySqlTest.TrialConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("equipment-test")
class EquipmentMaintenanceMySqlTest {
    private static final String PASSWORD="equipment-fixture-password";
    private static final Clock CLOCK=Clock.fixed(Instant.parse("2026-12-28T01:00:00Z"),VIETNAM);
    @Autowired DataSource source;
    @Autowired MaintenanceService service;
    @Autowired MockMvc mvc;
    AccountIdentity admin, manager, operator, tech1, tech2, resident;
    long elevator, pump;
    String suffix;
    final LocalDateTime eight=LocalDateTime.of(2026,12,28,8,0);

    @BeforeEach
    void fixture() throws Exception {
        suffix=UUID.randomUUID().toString().substring(0,8);
        admin=account("admin-"+suffix,AccountIdentity.Role.CAP_TAI_KHOAN);
        manager=account("manager-"+suffix,AccountIdentity.Role.NGHIEP_VU);
        operator=account("operator-"+suffix,AccountIdentity.Role.NGHIEP_VU);
        tech1=account("kt-a-"+suffix,AccountIdentity.Role.KY_THUAT_VIEN);
        tech2=account("kt-b-"+suffix,AccountIdentity.Role.KY_THUAT_VIEN);
        resident=account("resident-"+suffix,AccountIdentity.Role.RESIDENT);
        elevator=service.createDevice(manager,input("TM-"+suffix,"Thang máy số 1","Sảnh A"));
        pump=service.createDevice(operator,input("BOM-"+suffix,"Máy bơm nước","Tầng hầm B1"));
    }

    @Test
    void acceptanceIssuesKt01Kt02ChangesAssigneeAndCompletesOnlyOnce() throws Exception {
        var first=issueAndActivate("KT01");
        var second=issueAndActivate("KT02");
        long lift=service.createDevice(manager,input("TB-TM-01","Thang máy số 1","Sảnh A"));
        long water=service.createDevice(manager,input("TB-BOM-01","Máy bơm nước","Tầng hầm B1"));
        assertThatThrownBy(()->service.createDevice(manager,input(" tb-tm-01 ","Mã trùng","Sảnh A")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Mã thiết bị đã tồn tại");
        long id=service.createJob(manager,job(lift,eight,eight.plusHours(2),first.id()));
        assertThatThrownBy(()->service.createJob(manager,job(water,eight.plusHours(1),eight.plusHours(3),first.id())))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Trùng lịch");
        service.createJob(manager,job(water,eight.plusHours(2),eight.plusHours(3),first.id()));
        assertThatThrownBy(()->service.createJob(manager,job(lift,eight.plusHours(1),eight.plusHours(2),second.id())))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Trùng lịch");
        mvc.perform(post("/thiet-bi/cong-viec/"+id+"/sua").with(as(manager)).with(csrf()).param("version","0")
                        .param("deviceId",""+lift).param("description","Kiểm tra và vệ sinh cảm biến cửa")
                        .param("start",eight.toString()).param("end",eight.plusHours(2).toString()).param("technicianId",""+second.id()))
                .andExpect(redirectedUrl("/thiet-bi/cong-viec/"+id)).andExpect(flash().attributeExists("success"));
        mvc.perform(get("/ky-thuat/cong-viec/"+id).with(as(first))).andExpect(status().isNotFound());
        mvc.perform(post("/ky-thuat/cong-viec/"+id+"/bat-dau").with(as(first)).with(csrf()).param("version","0"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/ky-thuat/cong-viec").with(as(second))).andExpect(status().isOk())
                .andExpect(content().string(containsString("TB-TM-01")));
        var notifications = new vn.edu.hust.it3180.bluemoon.notification.ManagerNotifications(source);
        long unreadBefore = notifications.counts(manager).technicians();
        long otherUnreadBefore = notifications.counts(operator).technicians();
        mvc.perform(post("/ky-thuat/cong-viec/"+id+"/bat-dau").with(as(second)).with(csrf()).param("version","1"))
                .andExpect(flash().attributeExists("success"));
        assertThat(service.deviceDetail(manager,lift).device().status()).isEqualTo(DeviceStatus.DANG_BAO_TRI);
        String result="Đã kiểm tra và vệ sinh cảm biến cửa";
        for(int i=0;i<2;i++) mvc.perform(post("/ky-thuat/cong-viec/"+id+"/hoan-thanh").with(as(second)).with(csrf())
                        .param("version","2").param("result",result)).andExpect(flash().attributeExists("success"));
        var detail=service.jobDetail(manager,id);
        assertThat(detail.job().status()).isEqualTo(JobStatus.HOAN_THANH);
        assertThat(detail.job().result()).isEqualTo(result);
        assertThat(detail.job().actualStart()).isEqualTo(eight);
        assertThat(detail.job().actualEnd()).isEqualTo(eight);
        assertThat(detail.events()).extracting(Event::action).containsExactly("TAO_LICH","DOI_LICH_PHAN_CONG","BAT_DAU","HOAN_THANH");
        assertThat(detail.events().get(1).detail()).contains("KT01","KT02");
        var responses = service.technicianResponses(manager).stream().filter(item -> item.jobId() == id).toList();
        assertThat(responses).extracting(TechnicianResponse::action).containsExactly("HOAN_THANH", "BAT_DAU");
        assertThat(responses.get(0).detail()).isEqualTo(result);
        assertThat(responses.get(0).at()).isEqualTo(eight);
        assertThat(responses.get(0).technician()).isEqualTo(second.displayName());
        assertThatThrownBy(() -> service.technicianResponses(second)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.technicianResponses(admin)).isInstanceOf(SecurityException.class);
        assertThat(notifications.counts(manager).technicians()).isEqualTo(unreadBefore + 2);
        for (var response : responses) {
            notifications.markResponseRead(manager, response.eventId());
            notifications.markResponseRead(manager, response.eventId());
        }
        assertThat(notifications.counts(manager).technicians()).isEqualTo(unreadBefore);
        assertThat(notifications.counts(operator).technicians()).isEqualTo(otherUnreadBefore + 2);
        assertThat(notifications.readResponseIds(manager)).containsAll(responses.stream().map(TechnicianResponse::eventId).toList());
        assertThat(service.technicianResponses(manager).stream().filter(item -> item.jobId() == id).count()).isEqualTo(2);
        assertThatThrownBy(() -> notifications.markResponseRead(second, responses.get(0).eventId()))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> notifications.markResponseRead(manager, detail.events().get(0).id()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.deviceDetail(manager,lift).device().status()).isEqualTo(DeviceStatus.DANG_HOAT_DONG);
        mvc.perform(get("/thiet-bi/cong-viec/"+id).with(as(manager))).andExpect(status().isOk())
                .andExpect(content().string(containsString(result))).andExpect(content().string(containsString("28/12/2026 08:00:00")));
        mvc.perform(get("/thiet-bi/"+lift).with(as(manager))).andExpect(content().string(containsString("Lịch sử bảo trì")));
    }

    @Test
    void validatesSchedulesAssigneesStaleVersionsAndRetirement() throws Exception {
        for(Long bad : new Long[]{operator.id(),resident.id(),Long.MAX_VALUE})
            assertThatThrownBy(()->service.createJob(manager,job(elevator,eight,eight.plusHours(1),bad))).isInstanceOf(IllegalArgumentException.class);
        sql(db->{db.execute("UPDATE tai_khoan SET trang_thai='KHOA' WHERE id=?",tech2.id());return null;});
        assertThatThrownBy(()->service.createJob(manager,job(elevator,eight,eight.plusHours(1),tech2.id())))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("đang hoạt động");
        assertThatThrownBy(()->service.createJob(manager,job(elevator,eight.minusYears(1),eight.minusYears(1).plusHours(1),null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ngày đưa thiết bị");
        long id=service.createJob(manager,job(elevator,eight,eight.plusHours(1),null));
        assertThat(service.jobDetail(manager,id).job().status()).isEqualTo(JobStatus.CHO_PHAN_CONG);
        assertThatThrownBy(()->service.createJob(manager,job(elevator,eight.plusMinutes(30),eight.plusHours(2),null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Trùng lịch");
        assertThatThrownBy(()->service.retireDevice(manager,elevator,0)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("chưa kết thúc");
        service.updateJob(manager,id,0,job(elevator,eight,eight.plusHours(1),tech1.id()));
        assertThatThrownBy(()->service.updateJob(manager,id,0,job(elevator,eight,eight.plusHours(2),null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Dữ liệu đã thay đổi");
        assertThatThrownBy(()->service.updateDevice(manager,elevator,0,new DeviceInput("TM-"+suffix,"Tên","Loại","Vị trí",LocalDate.of(2027,1,1),"")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Ngày đưa vào sử dụng");
        assertThatThrownBy(()->service.cancel(manager,id,1," ")).isInstanceOf(IllegalArgumentException.class);
        service.cancel(manager,id,1,"Đổi kế hoạch");
        long replacement=service.createJob(manager,job(elevator,eight,eight.plusHours(1),tech1.id()));
        service.cancel(operator,replacement,0,"Không cần thực hiện");
        service.retireDevice(operator,elevator,0);
        assertThat(service.deviceDetail(manager,elevator).history()).hasSize(2);
        assertThatThrownBy(()->service.createJob(manager,job(elevator,eight,eight.plusHours(1),tech1.id())))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ngừng sử dụng");
        assertThat(service.devices(manager,"TM-"+suffix,"",DeviceStatus.NGUNG_SU_DUNG)).hasSize(1);
    }

    @Test
    void reschedulingAndReassignmentCheckBothCalendarsAndPermitAdjacentIntervals() throws Exception {
        long first=service.createJob(manager,job(elevator,eight,eight.plusHours(2),tech1.id()));
        long second=service.createJob(manager,job(pump,eight,eight.plusHours(1),tech2.id()));
        assertThatThrownBy(()->service.updateJob(manager,second,0,job(pump,eight,eight.plusHours(1),tech1.id())))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Trùng lịch");
        service.updateJob(manager,second,0,job(pump,eight.plusHours(2),eight.plusHours(3),tech1.id()));
        assertThatThrownBy(()->service.updateJob(manager,first,0,job(elevator,eight.plusHours(1),eight.plusHours(3),tech1.id())))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Trùng lịch");
        service.updateJob(manager,first,0,job(elevator,eight,eight.plusHours(2),null));
        assertThat(service.jobDetail(manager,first).job().status()).isEqualTo(JobStatus.CHO_PHAN_CONG);
        assertThat(service.jobDetail(manager,second).events()).hasSize(2);
    }

    @Test
    void overrunBlocksStartingOtherWorkAndCancellationRestoresTheDevice() throws Exception {
        long first=service.createJob(manager,job(elevator,eight,eight.plusHours(1),tech1.id()));
        long sameDevice=service.createJob(manager,job(elevator,eight.plusHours(1),eight.plusHours(2),tech2.id()));
        long sameTech=service.createJob(manager,job(pump,eight.plusHours(1),eight.plusHours(2),tech1.id()));
        assertThatThrownBy(()->service.complete(tech1,first,0,"Xong")).isInstanceOf(IllegalArgumentException.class);
        service.start(tech1,first,0);
        assertThatThrownBy(()->service.start(tech2,sameDevice,0)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("đang thực hiện");
        assertThatThrownBy(()->service.start(tech1,sameTech,0)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("đang thực hiện");
        assertThatThrownBy(()->service.updateJob(manager,first,1,job(elevator,eight,eight.plusHours(1),tech2.id())))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("trước khi công việc bắt đầu");
        assertThatThrownBy(()->service.complete(tech1,first,1," ")).isInstanceOf(IllegalArgumentException.class);
        service.cancel(manager,first,1,"Dừng để thay linh kiện");
        assertThat(service.jobDetail(manager,first).job().actualEnd()).isEqualTo(eight);
        assertThat(service.jobDetail(manager,first).job().cancellationReason()).isEqualTo("Dừng để thay linh kiện");
        assertThat(service.deviceDetail(manager,elevator).device().status()).isEqualTo(DeviceStatus.DANG_HOAT_DONG);
        service.start(tech2,sameDevice,0);
        service.start(tech1,sameTech,0);
        service.complete(tech2,sameDevice,1,"Hoàn tất");
        service.complete(tech1,sameTech,1,"Hoàn tất");
        assertThatThrownBy(()->service.cancel(manager,sameTech,2,"Hủy lại")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void serverScopeRejectsOtherTechniciansResidentsLockedSessionsAndForgedFilters() throws Exception {
        long id=service.createJob(manager,job(elevator,eight,eight.plusHours(1),tech1.id()));
        assertThat(service.jobs(tech2,new Filter(null,null,null,tech1.id(),null))).isEmpty();
        assertThatThrownBy(()->service.jobDetail(tech2,id)).isInstanceOf(NotFound.class);
        assertThatThrownBy(()->service.deviceDetail(tech2,elevator)).isInstanceOf(NotFound.class);
        assertThatThrownBy(()->service.start(tech2,id,0)).isInstanceOf(NotFound.class);
        assertThatThrownBy(()->service.complete(tech2,id,0,"Giả mạo")).isInstanceOf(NotFound.class);
        assertThatThrownBy(()->service.devices(resident,"","",null)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(()->service.createJob(tech1,job(pump,eight,eight.plusHours(1),tech1.id()))).isInstanceOf(SecurityException.class);
        mvc.perform(get("/ky-thuat/cong-viec/"+id).with(as(tech2))).andExpect(status().isNotFound());
        mvc.perform(get("/ky-thuat/thiet-bi/"+elevator).with(as(tech2))).andExpect(status().isNotFound());
        mvc.perform(get("/thiet-bi").with(as(resident))).andExpect(status().isForbidden());
        mvc.perform(post("/ky-thuat/cong-viec/"+id+"/bat-dau").with(as(tech1))).andExpect(status().isForbidden());
        sql(db->{db.execute("UPDATE tai_khoan SET trang_thai='KHOA' WHERE id=?",tech1.id());return null;});
        mvc.perform(get("/ky-thuat/cong-viec").with(as(tech1))).andExpect(status().isForbidden());
        mvc.perform(post("/ky-thuat/cong-viec/"+id+"/bat-dau").with(as(tech1)).with(csrf()).param("version","0"))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrencyProtectsEquipmentTechnicianAndReschedulingAcrossDevices() throws Exception {
        race(()->service.createJob(manager,job(elevator,eight,eight.plusHours(2),tech1.id())),
                ()->service.createJob(operator,job(pump,eight.plusHours(1),eight.plusHours(3),tech1.id())),1);
        var tomorrow=eight.plusDays(1);
        race(()->service.createJob(manager,job(elevator,tomorrow,tomorrow.plusHours(2),tech1.id())),
                ()->service.createJob(operator,job(elevator,tomorrow.plusHours(1),tomorrow.plusHours(3),tech2.id())),1);
        var next=eight.plusDays(2);
        long one=service.createJob(manager,job(elevator,next,next.plusHours(1),null));
        long two=service.createJob(manager,job(pump,next,next.plusHours(1),null));
        race(()->{service.updateJob(manager,one,0,job(elevator,next,next.plusHours(1),tech1.id()));return 1L;},
                ()->{service.updateJob(operator,two,0,job(pump,next,next.plusHours(1),tech1.id()));return 1L;},1);
    }

    @Test
    void concurrentStartAndRepeatedCompletionKeepOneExecutionAndAuditEntry() throws Exception {
        long one=service.createJob(manager,job(elevator,eight,eight.plusHours(1),tech1.id()));
        long two=service.createJob(manager,job(pump,eight.plusHours(1),eight.plusHours(2),tech1.id()));
        race(()->{service.start(tech1,one,0);return 1L;},()->{service.start(tech1,two,0);return 1L;},1);
        long running=service.jobDetail(manager,one).job().status()==JobStatus.DANG_THUC_HIEN?one:two;
        race(()->{service.complete(tech1,running,1,"Đã kiểm tra");return 1L;},
                ()->{service.complete(tech1,running,1,"Đã kiểm tra");return 1L;},2);
        assertThat(service.jobDetail(manager,running).events()).filteredOn(e->e.action().equals("HOAN_THANH")).hasSize(1);
    }

    @Test
    void sqlFailureRollsBackWorkDeviceAndHistoryTogether() throws Exception {
        DataSource failing=mock(DataSource.class);
        when(failing.getConnection()).thenAnswer(invocation->{
            Connection actual=source.getConnection();
            return Proxy.newProxyInstance(Connection.class.getClassLoader(),new Class<?>[]{Connection.class},(proxy,method,args)->{
                if(method.getName().equals("prepareStatement") && ((String)args[0]).startsWith("INSERT INTO lich_su_bao_tri"))
                    throw new SQLException("Injected audit failure");
                try { return method.invoke(actual,args); } catch(InvocationTargetException error) { throw error.getCause(); }
            });
        });
        var broken=new MaintenanceService(failing,CLOCK);
        assertThatThrownBy(()->broken.createJob(manager,job(elevator,eight,eight.plusHours(1),tech1.id())))
                .isInstanceOf(SQLException.class).hasMessageContaining("Injected");
        assertThat(service.deviceDetail(manager,elevator).history()).isEmpty();
        long id=service.createJob(manager,job(elevator,eight,eight.plusHours(1),tech1.id()));
        assertThatThrownBy(()->broken.start(tech1,id,0)).isInstanceOf(SQLException.class);
        assertThat(service.jobDetail(manager,id).job().status()).isEqualTo(JobStatus.DA_PHAN_CONG);
        assertThat(service.deviceDetail(manager,elevator).device().status()).isEqualTo(DeviceStatus.DANG_HOAT_DONG);
        service.start(tech1,id,0);
        assertThatThrownBy(()->broken.complete(tech1,id,1,"Đã xong")).isInstanceOf(SQLException.class);
        assertThat(service.jobDetail(manager,id).job().status()).isEqualTo(JobStatus.DANG_THUC_HIEN);
        assertThat(service.jobDetail(manager,id).events()).hasSize(2);
        assertThat(service.deviceDetail(manager,elevator).device().status()).isEqualTo(DeviceStatus.DANG_BAO_TRI);
        service.complete(tech1,id,1,"Đã xong");
        assertThat(service.jobDetail(manager,id).events()).hasSize(3);
    }

    @Test
    void filtersAndOverdueUseVietnamTimeAndPreserveCancelledWork() throws Exception {
        long id=service.createJob(manager,job(elevator,eight.minusHours(2),eight.minusHours(1),null));
        assertThat(service.now()).isEqualTo(eight);
        assertThat(service.jobDetail(manager,id).job().overdue(service.now())).isTrue();
        assertThat(service.jobs(manager,new Filter(eight.toLocalDate(),eight.toLocalDate(),elevator,null,JobStatus.CHO_PHAN_CONG)))
                .extracting(Job::id).containsExactly(id);
        mvc.perform(get("/thiet-bi/lich-bao-tri").with(as(manager)).param("deviceId",""+elevator))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Quá hạn")));
        service.cancel(manager,id,0,"Hủy lịch quá hạn");
        assertThat(service.jobDetail(manager,id).job().overdue(service.now())).isFalse();
        assertThat(service.jobs(manager,new Filter(null,null,elevator,null,JobStatus.DA_HUY))).hasSize(1);
    }

    @Test
    void assignsAServiceRequestWithoutEquipmentAndKeepsTheResidentReplySeparate() throws Exception {
        var feedback = new ResidentFeedback(source);
        long request = sql(db -> {
            long home = db.insert("INSERT INTO ho_khau(ma_ho,tao_luc) VALUES (?,UTC_TIMESTAMP(3))", "YC-" + suffix);
            return db.insert("""
                    INSERT INTO phan_anh_cu_dan(tai_khoan_id,ho_khau_id,loai,noi_dung)
                    VALUES (?,?,'KHAC','Vòi nước bị rò tại căn 302')
                    """, resident.id(), home);
        });
        String base = "/thiet-bi/cong-viec";
        mvc.perform(get(base+"/them").with(as(operator)).param("feedbackId",""+request))
                .andExpect(status().isOk()).andExpect(content().string(containsString("PA-"+request)));
        var task = new JobInput(null,"Sửa vòi nước căn 302",eight,eight.plusHours(1),tech1.id(),"");
        assertThatThrownBy(() -> service.createJob(operator,task)).isInstanceOf(IllegalArgumentException.class);
        mvc.perform(post(base).with(as(operator)).with(csrf()).param("description",task.description())
                        .param("feedbackId",""+request).param("start",eight.toString()).param("end",eight.plusHours(1).toString())
                        .param("technicianId",""+tech1.id()))
                .andExpect(flash().attributeExists("success"));
        var item = feedback.forAssignment(request);
        assertThat(item.openJob()).isTrue();
        long id = item.jobId();
        mvc.perform(get(base+"/"+id).with(as(operator))).andExpect(status().isOk())
                .andExpect(content().string(containsString("PA-"+request)));
        mvc.perform(get(base+"/"+id+"/sua").with(as(operator))).andExpect(status().isOk());
        mvc.perform(get("/ky-thuat/cong-viec/"+id).with(as(tech1))).andExpect(status().isOk());
        assertThatThrownBy(() -> service.createJob(manager,new JobInput(null,"Xử lý",eight.plusHours(2),
                eight.plusHours(3),tech2.id(),""),request)).isInstanceOf(IllegalArgumentException.class);
        var closed = ResidentFeedback.State.DA_XU_LY;
        assertThatThrownBy(() -> feedback.respond(request,manager.id(),closed,"Đã xong",null))
                .isInstanceOf(IllegalStateException.class);
        service.start(tech1,id,0);
        service.complete(tech1,id,1,"Đã thay gioăng");
        assertThat(feedback.forAssignment(request).result()).isEqualTo("Đã thay gioăng");
        assertThat(feedback.forAssignment(request).response()).isNull();
        assertThatThrownBy(() -> feedback.respond(request,manager.id(),closed," ",null)).isInstanceOf(IllegalArgumentException.class);
        feedback.respond(request,manager.id(),closed,"Đã sửa vòi nước.",ResidentFeedback.Kind.KY_THUAT);
        assertThat(feedback.forAssignment(request).kind()).isEqualTo(ResidentFeedback.Kind.KY_THUAT);
        assertThat(feedback.forAssignment(request).canAssign()).isFalse();
        assertThatThrownBy(() -> service.createJob(operator,task,request)).isInstanceOf(IllegalArgumentException.class);
        assertThat(this.<List<Long>>sql(db -> db.rows("SELECT id FROM thong_bao_cu_dan WHERE loai='PHAN_ANH' AND nguon_id=?",
                r -> r.getLong(1),request))).hasSize(1);
    }

    private AccountIdentity issueAndActivate(String name) throws Exception {
        mvc.perform(post("/dang-ky").with(csrf()).param("group","KY_THUAT_VIEN").param("identityNumber","ID-"+name+"01").param("displayName",name).param("email",name+"@example.test"))
                .andExpect(redirectedUrl("/dang-ky?daGui"));
        long request=sql(db->db.rows("SELECT id FROM yeu_cau_dang_ky WHERE ho_ten=?",r->r.getLong(1),name).get(0));
        var approved=mvc.perform(post("/cu-tru/tai-khoan-cu-dan/"+request+"/duyet-ky-thuat-vien").param("username",name).with(as(manager)).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var matcher=Pattern.compile("<code class=\"activation-code\">([^<]+)</code>").matcher(approved);
        assertThat(matcher.find()).isTrue();
        mvc.perform(post("/kich-hoat").with(csrf()).param("username",name).param("code",matcher.group(1))
                        .param("password",PASSWORD).param("confirmation",PASSWORD)).andExpect(redirectedUrl("/dang-nhap?daKichHoat"));
        var login=mvc.perform(post("/dang-nhap").with(csrf()).param("username",name).param("password",PASSWORD))
                .andExpect(redirectedUrl("/ky-thuat/cong-viec")).andReturn();
        assertThat((MockHttpSession)login.getRequest().getSession(false)).isNotNull();
        long id=sql(db->db.rows("SELECT id FROM tai_khoan WHERE ten_dang_nhap=? AND quyen='KY_THUAT_VIEN' AND nhan_khau_id IS NULL",
                r->r.getLong(1),name.toLowerCase()).get(0));
        return new AccountIdentity(id,name.toLowerCase(),name,AccountIdentity.Role.KY_THUAT_VIEN);
    }
    private AccountIdentity account(String name, AccountIdentity.Role role) throws SQLException {
        long id=sql(db->{
            Long person=role==AccountIdentity.Role.RESIDENT?db.insert("INSERT INTO nhan_khau(ho_ten) VALUES (?)",name):null;
            return db.insert("INSERT INTO tai_khoan(ten_dang_nhap,ho_ten,quyen,trang_thai,mat_khau_bam,nhan_khau_id,tao_luc) VALUES (?,?,?,'HOAT_DONG',?,?,UTC_TIMESTAMP(3))",
                    name,name,role,new BCryptPasswordEncoder(4).encode(PASSWORD),person);
        });
        return new AccountIdentity(id,name,name,role);
    }
    private DeviceInput input(String code,String name,String place) { return new DeviceInput(code,name,"Thiết bị chung",place,LocalDate.of(2026,1,1),""); }
    private JobInput job(long device,LocalDateTime start,LocalDateTime end,Long technician) { return new JobInput(device,"Kiểm tra bảo trì",start,end,technician,""); }
    private <T>T sql(BillingSql.Work<T> work)throws SQLException{return BillingSql.transaction(source,work);}
    private static RequestPostProcessor as(AccountIdentity actor) { return authentication(UsernamePasswordAuthenticationToken.authenticated(actor,null,List.of(new SimpleGrantedAuthority("ROLE_"+actor.role())))); }
    @FunctionalInterface interface Attempt { long run()throws Exception; }
    private void race(Attempt first,Attempt second,long successes)throws Exception {
        var ready=new CountDownLatch(2);var start=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        try {
            var futures=new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for(var attempt:List.of(first,second)) futures.add(pool.submit(()->{
                ready.countDown();if(!start.await(15,TimeUnit.SECONDS))throw new IllegalStateException("Barrier timeout");
                try{attempt.run();return true;}catch(IllegalArgumentException conflict){return false;}
            }));
            assertThat(ready.await(15,TimeUnit.SECONDS)).isTrue();start.countDown();
            long count=0;for(var future:futures)if(future.get(25,TimeUnit.SECONDS))count++;
            assertThat(count).isEqualTo(successes);
        }finally{start.countDown();pool.shutdownNow();}
    }
    @Configuration(proxyBeanMethods=false) @Profile("equipment-test") @EnableAutoConfiguration
    @Import({SecurityConfiguration.class,MaintenanceController.class,
            ResidentFeedback.class,PublicAccountController.class,WorkspaceController.class,
            PersonalAccountController.class,PaymentSlips.class})
    static class TrialConfig {
        @Bean DataSource dataSource(){
            var flyway=Flyway.configure().dataSource(System.getenv("EQUIPMENT_TEST_DB_URL"),System.getenv("EQUIPMENT_TEST_DB_USER"),System.getenv("EQUIPMENT_TEST_DB_PASSWORD")).load();
            flyway.migrate();return flyway.getConfiguration().getDataSource();
        }
        @Bean MaintenanceService maintenance(DataSource source){return new MaintenanceService(source,CLOCK);}
        @Bean AccountService accounts(DataSource source){return new AccountService(source);}
    }
}
