package vn.edu.hust.it3180.bluemoon.web;

import java.net.URI;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A real servlet response catches premature buffer flushes that MockMvc does not. */
@SpringBootTest(classes = LoginPageHttpTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginPageHttpTest {
    @LocalServerPort
    int port;

    @MockitoBean
    AccountService accounts;

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({PublicAccountController.class, SecurityConfiguration.class})
    static class TestApplication { }

    @Test
    void newSessionReceivesTheCompleteLoginFormAndAccountLinks() throws Exception {
        var response = get("/dang-nhap");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().allValues("set-cookie"))
                .anyMatch(cookie -> cookie.startsWith("JSESSIONID="));
        assertThat(response.body()).contains("name=\"username\"", "name=\"password\"",
                "name=\"_csrf\"", "action=\"/dang-nhap\"", "method=\"post\"",
                "type=\"submit\"", "href=\"/dang-ky\"", "href=\"/kich-hoat\"", "</html>");
    }

    @Test
    void feedbackPagesAlsoRenderTheWholeFormForNewSessions() throws Exception {
        for (var query : new String[] {"loi", "daThoat", "daKichHoat"}) {
            var response = get("/dang-nhap?" + query);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("class=\"notice ", "name=\"username\"",
                    "name=\"password\"", "name=\"_csrf\"", "</html>");
        }
    }

    @Test
    void loginAssetsAreAvailableWithoutAuthentication() throws Exception {
        for (var path : new String[] {"/css/bluemoon.css", "/css/login.css", "/css/register.css",
                "/css/auth.css", "/css/login-buildings.svg"}) {
            var response = get(path);
            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(response.body()).as(path).isNotBlank();
        }
    }

    @Test
    void newSessionReceivesTheCompleteAccountRequestForm() throws Exception {
        var response = get("/dang-ky");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("action=\"/dang-ky\"", "method=\"post\"", "name=\"_csrf\"",
                "value=\"CU_DAN\"", "value=\"KY_THUAT_VIEN\"", "value=\"BAN_QUAN_LY\"",
                "name=\"displayName\"", "name=\"identityNumber\"", "name=\"email\"", "name=\"phone\"",
                "type=\"submit\"", "href=\"/dang-nhap\"", "</html>");
        var successPage = get("/dang-ky?daGui");
        assertThat(successPage.statusCode()).isEqualTo(200);
        assertThat(successPage.body()).contains("class=\"notice success\"", "name=\"displayName\"", "</html>");
    }

    @Test
    void accountRequestPostsTheSelectedGroupThroughTheExistingController() throws Exception {
        for (var group : AccountService.RequestGroup.values()) {
            var response = postAccountRequest(group);
            assertThat(response.statusCode()).as(group.name()).isEqualTo(302);
            assertThat(response.headers().firstValue("location").map(URI::create)
                    .map(uri -> uri.getPath() + "?" + uri.getQuery())).hasValue("/dang-ky?daGui");
            verify(accounts).requestAccount("012345678901", "Sample Name", "sample@example.com", "", group);
        }
    }

    @Test
    void rejectedAccountRequestKeepsTheErrorInputAndSelectedRole() throws Exception {
        doThrow(new IllegalArgumentException("Số định danh không hợp lệ."))
                .when(accounts).requestAccount("012345678901", "Sample Name", "sample@example.com", "",
                        AccountService.RequestGroup.BAN_QUAN_LY);
        var response = postAccountRequest(AccountService.RequestGroup.BAN_QUAN_LY);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("Số định danh không hợp lệ.", "value=\"Sample Name\"",
                "value=\"012345678901\"", "value=\"sample@example.com\"", "</html>");
        assertThat(response.body()).containsPattern("value=\"BAN_QUAN_LY\"[^>]*checked");
        assertThat(response.body()).doesNotContainPattern("id=\"identityNumber\"[^>]*required");
    }

    @Test
    void allThreePagesHaveTheSharedLayoutCompleteFormAndCurrentNavigation() throws Exception {
        var titles = Map.of("/dang-nhap", "Đăng nhập", "/dang-ky", "Yêu cầu cấp tài khoản",
                "/kich-hoat", "Kích hoạt tài khoản");
        for (var entry : titles.entrySet()) {
            var response = get(entry.getKey());
            assertThat(response.statusCode()).as(entry.getKey()).isEqualTo(200);
            assertThat(response.body()).contains("<title>" + entry.getValue() + " · BlueMoon</title>",
                    "class=\"login-shell\"", "class=\"auth-navigation\"", "Nhóm 15",
                    "href=\"/css/auth.css\"", "name=\"_csrf\"", "</html>")
                    .containsOnlyOnce("<html").containsOnlyOnce("</html>")
                    .containsOnlyOnce("<form ").containsOnlyOnce("aria-current=\"page\"");
            assertThat(response.body()).containsPattern("href=\"" + entry.getKey()
                    + "\"[^>]*aria-current=\"page\"");
        }
        var activation = get("/kich-hoat");
        assertThat(activation.body()).contains("name=\"username\"", "name=\"code\"",
                "name=\"password\"", "name=\"confirmation\"", "id=\"password-rules\"",
                "aria-controls=\"password\"", "aria-controls=\"confirmation\"");
    }

    @Test
    void activationPostsToTheExistingServiceThenRedirectsToSignIn() throws Exception {
        when(accounts.activate("sample_user", "sample-code", "SamplePassword123!")).thenReturn(true);
        var response = postActivation("SamplePassword123!", "SamplePassword123!");
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("location").map(URI::create)
                .map(uri -> uri.getPath() + "?" + uri.getQuery())).hasValue("/dang-nhap?daKichHoat");
        verify(accounts).activate("sample_user", "sample-code", "SamplePassword123!");
    }

    @Test
    void activationErrorsKeepTheFormWithoutEchoingPasswordOrActivationCode() throws Exception {
        var mismatch = postActivation("SamplePassword123!", "DifferentPassword123!");
        assertActivationError(mismatch, "Hai mật khẩu đã nhập chưa khớp.");

        var invalidCode = postActivation("SamplePassword123!", "SamplePassword123!");
        assertActivationError(invalidCode, "Mã kích hoạt không hợp lệ hoặc đã hết hạn.");

        when(accounts.activate("sample_user", "sample-code", "short"))
                .thenThrow(new IllegalArgumentException("Mật khẩu phải có ít nhất 12 ký tự và tối đa 72 byte UTF-8."));
        var weakPassword = postActivation("short", "short");
        assertActivationError(weakPassword, "Mật khẩu phải có ít nhất 12 ký tự và tối đa 72 byte UTF-8.");
        assertThat(weakPassword.body()).doesNotContain("value=\"short\"");
    }

    private void assertActivationError(HttpResponse<String> response, String message) {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains(message, "name=\"password\"", "name=\"confirmation\"", "</html>")
                .doesNotContain("SamplePassword123!", "DifferentPassword123!", "sample-code");
    }

    private HttpResponse<String> postActivation(String password, String confirmation) throws Exception {
        return postForm("/kich-hoat", Map.of("username", "sample_user", "code", "sample-code",
                "password", password, "confirmation", confirmation));
    }

    private HttpResponse<String> postAccountRequest(AccountService.RequestGroup group) throws Exception {
        return postForm("/dang-ky", Map.of("group", group.name(), "displayName", "Sample Name",
                "identityNumber", "012345678901", "email", "sample@example.com", "phone", ""));
    }

    private HttpResponse<String> postForm(String path, Map<String, String> fields) throws Exception {
        var client = HttpClient.newBuilder()
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        var uri = URI.create("http://127.0.0.1:" + port + path);
        var page = client.send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString());
        var csrf = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(page.body());
        assertThat(csrf.find()).isTrue();
        var body = "_csrf=" + URLEncoder.encode(csrf.group(1), StandardCharsets.UTF_8) + "&"
                + fields.entrySet().stream().map(entry -> entry.getKey() + "="
                + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
        return client.send(HttpRequest.newBuilder(uri).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws Exception {
        // No cookie handler: every request represents a fresh anonymous browser session.
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
