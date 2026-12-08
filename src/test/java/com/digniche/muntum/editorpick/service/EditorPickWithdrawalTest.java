package com.digniche.muntum.editorpick.service;

import com.digniche.muntum.Announcement.repository.AnnouncementRepository;
import com.digniche.muntum.auth.dto.request.WithdrawRequest;
import com.digniche.muntum.auth.service.AccessTokenService;
import com.digniche.muntum.auth.service.AuthService;
import com.digniche.muntum.auth.social.*;
import com.digniche.muntum.curator.repository.CuratorApplicationRepository;
import com.digniche.muntum.editorpick.repository.EditorPickRepository;
import com.digniche.muntum.global.config.AuditorAwareImpl;
import com.digniche.muntum.global.redis.RefreshTokenService;
import com.digniche.muntum.keyword.repository.KeywordRepository;
import com.digniche.muntum.keyword.repository.UserKeywordRepository;
import com.digniche.muntum.program.repository.ProgramRepository;
import com.digniche.muntum.programreaction.repository.ProgramReactionRepository;
import com.digniche.muntum.scrap.repository.ScrapRepository;
import com.digniche.muntum.suggestion.repository.SpotSuggestionRepository;
import com.digniche.muntum.user.entity.User;
import com.digniche.muntum.user.entity.UserRole;
import com.digniche.muntum.user.repository.*;
import com.digniche.muntum.user.service.UserProfileImageService;
import com.digniche.muntum.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.digniche.muntum.curation.repository.CurationImageRepository;
import com.digniche.muntum.curation.repository.CurationRepository;
import com.digniche.muntum.curation.service.CurationService;
import com.digniche.muntum.curationlike.service.CurationLikeService;
import com.digniche.muntum.keyword.repository.ProgramKeywordRepository;
import com.digniche.muntum.program.repository.ProgramImageRepository;
import com.digniche.muntum.search.service.RecentSearchService;

@ExtendWith(MockitoExtension.class)
class EditorPickWithdrawalTest {
    private static final UUID USER_ID = UUID.randomUUID();
    @Mock UserRepository users;
    @Mock SpotSuggestionRepository suggestions;
    @Mock ScrapRepository scraps;
    @Mock ProgramReactionRepository reactions;
    @Mock UserKeywordRepository userKeywords;
    @Mock KeywordRepository keywords;
    @Mock ProgramRepository programs;
    @Mock UserTermsAgreementRepository agreements;
    @Mock AnnouncementRepository announcements;
    @Mock EditorPickRepository picks;
    @Mock CuratorApplicationRepository applications;
    @Mock TermsRepository terms;
    @Mock SocialAccountRepository socialAccounts;
    @Mock RefreshTokenService refreshTokens;
    @Mock AccessTokenService accessTokens;
    @Mock AuthService authService;
    @Mock UserProfileImageService profileImages;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AppleTokenVerifier appleVerifier;
    @Mock AppleTokenClient appleClient;
    @Mock KakaoTokenVerifier kakaoVerifier;
    @Mock KakaoTokenClient kakaoClient;
    @Mock SocialTokenCipher cipher;
    @Mock PlatformTransactionManager transactionManager;
    @Mock TransactionStatus transactionStatus;
    @Mock CurationLikeService curationLikeService;
    @Mock CurationService curationService;
    @Mock CurationRepository curationRepository;
    @Mock CurationImageRepository curationImageRepository;
    @Mock ProgramImageRepository programImageRepository;
    @Mock ProgramKeywordRepository programKeywordRepository;
    @Mock RecentSearchService recentSearchService;
    @InjectMocks UserService service;

    @BeforeEach
    void setUp() {
        // Mock transaction manager does not create Spring synchronization itself.
        // Only verify orchestration; actual DB/commit behavior is tested separately.
        TransactionSynchronizationManager.initSynchronization();
        when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void managerWithdrawalReplacesAuditBeforeDeletingUser() {
        assertWithdrawal(UserRole.MANAGER);
    }

    @Test
    void currentAudienceAlsoReplacesAuditBecauseFormerManagerIsPossible() {
        assertWithdrawal(UserRole.AUDIENCE);
    }

    @Test
    void auditFailureRollsBackAndDoesNotDeleteUserOrInvalidateSessions() {
        User user = setupUser(UserRole.MANAGER);
        UUID withdrawn = AuditorAwareImpl.toWithdrawnUserUuid("MANAGER", USER_ID);
        doThrow(new IllegalStateException("audit failed")).when(picks).replaceUpdatedByWith(USER_ID, withdrawn);
        assertThrows(IllegalStateException.class, () -> service.withdraw(USER_ID,
                new WithdrawRequest("password", null, null, null), "token"));
        verify(transactionManager).rollback(transactionStatus);
        verify(transactionManager, never()).commit(any());
        verify(users, never()).delete(user);
        verifyNoInteractions(refreshTokens, accessTokens);
    }

    private void assertWithdrawal(UserRole role) {
        User user = setupUser(role);
        UUID withdrawn = AuditorAwareImpl.toWithdrawnUserUuid(role.name(), USER_ID);
        service.withdraw(USER_ID, new WithdrawRequest("password", null, null, null), "token");
        InOrder order = inOrder(picks, users, transactionManager, refreshTokens);
        order.verify(picks).replaceCreatedByWith(USER_ID, withdrawn);
        order.verify(picks).replaceUpdatedByWith(USER_ID, withdrawn);
        order.verify(picks).replaceDeletedByWith(USER_ID, withdrawn);
        order.verify(users).delete(user);
        order.verify(transactionManager).commit(transactionStatus);
        order.verify(refreshTokens).delete(USER_ID);
    }

    private User setupUser(UserRole role) {
        User user = mock(User.class);

        when(user.getId()).thenReturn(USER_ID);
        when(user.getRole()).thenReturn(role);
        when(user.getPassword()).thenReturn("hash");

        when(users.findById(USER_ID))
                .thenReturn(Optional.of(user));

        when(users.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(socialAccounts.findByUserId(USER_ID))
                .thenReturn(Optional.empty());

        when(passwordEncoder.matches("password", "hash"))
                .thenReturn(true);

        return user;
    }
}
