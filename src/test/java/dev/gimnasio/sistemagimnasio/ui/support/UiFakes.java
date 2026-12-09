package dev.gimnasio.sistemagimnasio.ui.support;

import dev.gimnasio.sistemagimnasio.application.fakes.ImmediateTransactions;
import dev.gimnasio.sistemagimnasio.application.fakes.InMemoryFolioSeries;
import dev.gimnasio.sistemagimnasio.application.fakes.InMemoryMembers;
import dev.gimnasio.sistemagimnasio.application.fakes.InMemoryMembershipPayments;
import dev.gimnasio.sistemagimnasio.application.fakes.InMemoryMemberships;
import dev.gimnasio.sistemagimnasio.application.fakes.InMemoryPaymentMethods;
import dev.gimnasio.sistemagimnasio.application.fakes.InMemoryPlans;
import dev.gimnasio.sistemagimnasio.application.fakes.InMemorySettings;
import dev.gimnasio.sistemagimnasio.application.port.out.PasswordHasher;
import dev.gimnasio.sistemagimnasio.application.port.out.UserCredentials;
import dev.gimnasio.sistemagimnasio.application.port.out.UserRepository;
import dev.gimnasio.sistemagimnasio.application.shared.Authorizer;
import dev.gimnasio.sistemagimnasio.application.usecase.authenticate.Authenticate;
import dev.gimnasio.sistemagimnasio.application.usecase.gyminfo.GetGymInfo;
import dev.gimnasio.sistemagimnasio.application.usecase.paymentmethods.CreatePaymentMethod;
import dev.gimnasio.sistemagimnasio.application.usecase.paymentmethods.DeletePaymentMethod;
import dev.gimnasio.sistemagimnasio.application.usecase.paymentmethods.ListPaymentMethods;
import dev.gimnasio.sistemagimnasio.application.usecase.paymentmethods.SetPaymentMethodActive;
import dev.gimnasio.sistemagimnasio.application.usecase.paymentmethods.UpdatePaymentMethod;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.ChargeMembership;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.GetMembershipReceipt;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.ListChargeOptions;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.PreviewMembershipCharge;
import dev.gimnasio.sistemagimnasio.application.usecase.billing.PrintMembershipReceipt;
import dev.gimnasio.sistemagimnasio.application.usecase.members.DeleteMember;
import dev.gimnasio.sistemagimnasio.application.usecase.members.RegisterMember;
import dev.gimnasio.sistemagimnasio.application.usecase.members.SearchMembers;
import dev.gimnasio.sistemagimnasio.application.usecase.members.UpdateMember;
import dev.gimnasio.sistemagimnasio.application.usecase.plans.CreatePlan;
import dev.gimnasio.sistemagimnasio.application.usecase.plans.DeletePlan;
import dev.gimnasio.sistemagimnasio.application.usecase.plans.ListPlans;
import dev.gimnasio.sistemagimnasio.application.usecase.plans.PreviewPlanSavings;
import dev.gimnasio.sistemagimnasio.application.usecase.plans.SetPlanActive;
import dev.gimnasio.sistemagimnasio.application.usecase.plans.UpdatePlan;
import dev.gimnasio.sistemagimnasio.application.usecase.settings.GetSettings;
import dev.gimnasio.sistemagimnasio.application.usecase.settings.UpdateSettings;
import dev.gimnasio.sistemagimnasio.domain.user.Role;
import dev.gimnasio.sistemagimnasio.domain.user.User;
import dev.gimnasio.sistemagimnasio.ui.common.Themes;
import dev.gimnasio.sistemagimnasio.ui.common.UseCases;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Casos de uso reales sobre repositorios en memoria, para probar la UI sin base de datos. */
public final class UiFakes {
    /** Contraseña de las cuentas de prueba en memoria; solo existe en estas pruebas. */
    public static final String PASSWORD = "prueba-ui-1";
    public static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    private UiFakes() {
    }

    /** Usuarios con contraseña {@link #PASSWORD}; el hash es falso. */
    public static final class Users implements UserRepository {
        private final Map<Long, User> byId = new LinkedHashMap<>();
        /** Si se pone, cada búsqueda de credenciales espera a que se libere (para ver el estado «Entrando…»). */
        public volatile CountDownLatch gate;
        /** Igual, pero para la relectura del actor que hace cada caso de uso al revisar el permiso. */
        public volatile CountDownLatch idGate;
        public volatile int lookups;
        /** Si se pone, cada búsqueda de credenciales lanza este error (para simular la base caída). */
        public volatile RuntimeException failure;

        public User add(String name, String username, Role role, boolean active) {
            // Ids que no se repiten aunque se borre a alguien.
            User user = new User(byId.keySet().stream().mapToLong(Long::longValue).max().orElse(0) + 1, name,
                    username, role, active);
            byId.put(user.id(), user);
            return user;
        }

        @Override
        public Optional<UserCredentials> findCredentialsByUsername(String username) {
            lookups++;
            if (failure != null) {
                throw failure;
            }
            CountDownLatch wait = gate;
            if (wait != null) {
                try {
                    wait.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return byId.values().stream()
                    .filter(user -> user.username().equalsIgnoreCase(username))
                    .map(user -> new UserCredentials(user, "hash-falso"))
                    .findFirst();
        }

        @Override
        public Optional<User> findById(long id) {
            CountDownLatch wait = idGate;
            if (wait != null) {
                try {
                    wait.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<User> findAll() {
            // Mismo orden que PostgresUserRepository: primero los activos; en cada grupo, por nombre.
            return byId.values().stream()
                    .sorted(Comparator.comparing((User user) -> !user.active())
                            .thenComparing(user -> user.name().toLowerCase())
                            .thenComparing(User::id))
                    .toList();
        }

        @Override
        public int count() {
            return byId.size();
        }

        @Override
        public boolean existsByUsername(String username, Long excludeId) {
            return byId.values().stream()
                    .anyMatch(user -> user.username().equalsIgnoreCase(username) && !Objects.equals(user.id(), excludeId));
        }

        @Override
        public int countActiveAdmins() {
            return (int) byId.values().stream().filter(user -> user.active() && user.role() == Role.ADMINISTRADOR).count();
        }

        @Override
        public User insert(User user, String passwordHash) {
            return add(user.name(), user.username(), user.role(), user.active());
        }

        @Override
        public void update(User user) {
            byId.put(user.id(), user);
        }

        @Override
        public void updatePasswordHash(long id, String passwordHash) {
            // Todas las cuentas de prueba usan PASSWORD; el hash no se guarda.
        }

        /** Quienes «ya registraron cobros», para probar que no se pueden eliminar. */
        public final java.util.Set<Long> withOperations = java.util.concurrent.ConcurrentHashMap.newKeySet();

        @Override
        public boolean hasOperations(long id) {
            return withOperations.contains(id);
        }

        @Override
        public void delete(long id) {
            byId.remove(id);
        }
    }

    public static final PasswordHasher HASHER = new PasswordHasher() {
        @Override
        public String hash(String rawPassword) {
            return "hash-falso";
        }

        @Override
        public boolean matches(String rawPassword, String passwordHash) {
            return PASSWORD.equals(rawPassword);
        }
    };

    public static UseCases useCases(Users users) {
        return new Backend(users).useCases();
    }

    /** Los repositorios en memoria detrás de los casos de uso, para prepararlos o revisarlos en una prueba. */
    public static final class Backend {
        public final Users users;
        public final InMemorySettings settings = new InMemorySettings();
        public final InMemoryFolioSeries folios = new InMemoryFolioSeries();
        public final InMemoryPaymentMethods methods = new InMemoryPaymentMethods();
        public final InMemoryPlans plans = new InMemoryPlans();
        public final InMemoryMemberships memberships = new InMemoryMemberships(settings, plans);
        public final InMemoryMembers members = new InMemoryMembers(memberships, plans);
        private final Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        public final InMemoryMembershipPayments payments = new InMemoryMembershipPayments(plans, methods,
                memberships, folios, clock);
        public final dev.gimnasio.sistemagimnasio.application.fakes.RecordingReceiptPrinter printer =
                new dev.gimnasio.sistemagimnasio.application.fakes.RecordingReceiptPrinter();

        public Backend(Users users) {
            this.users = users;
        }

        private GetMembershipReceipt receipt() {
            return new GetMembershipReceipt(payments, memberships, members, plans, methods, users, settings,
                    new Authorizer(users));
        }

        public UseCases useCases() {
            var transactions = new ImmediateTransactions();
            var authorizer = new Authorizer(users);
            return new UseCases(
                    new Authenticate(users, HASHER),
                    new GetGymInfo(settings, clock),
                    new GetSettings(settings, folios, payments, authorizer),
                    new UpdateSettings(settings, folios, payments, transactions, authorizer),
                    new ListPaymentMethods(methods, authorizer),
                    new CreatePaymentMethod(methods, transactions, authorizer),
                    new UpdatePaymentMethod(methods, transactions, authorizer),
                    new SetPaymentMethodActive(methods, transactions, authorizer),
                    new DeletePaymentMethod(methods, transactions, authorizer),
                    new ListPlans(plans, authorizer),
                    new PreviewPlanSavings(plans, authorizer),
                    new CreatePlan(plans, transactions, authorizer),
                    new UpdatePlan(plans, transactions, authorizer),
                    new SetPlanActive(plans, transactions, authorizer),
                    new DeletePlan(plans, transactions, authorizer),
                    new SearchMembers(members, settings, authorizer, clock),
                    new RegisterMember(members, memberships, plans, settings, transactions, authorizer, clock),
                    new UpdateMember(members, memberships, plans, settings, transactions, authorizer, clock),
                    new DeleteMember(members, transactions, authorizer),
                    new ListChargeOptions(plans, methods, authorizer),
                    new PreviewMembershipCharge(members, memberships, plans, methods, settings, authorizer, clock),
                    new ChargeMembership(members, memberships, plans, methods, settings, payments, users,
                            transactions, authorizer, clock),
                    receipt(),
                    new PrintMembershipReceipt(receipt(), printer),
                    new dev.gimnasio.sistemagimnasio.application.usecase.summary.GetDaySummary(members, memberships,
                            plans, settings, payments, methods, users, authorizer, clock),
                    new dev.gimnasio.sistemagimnasio.application.usecase.users.ListUsers(users, authorizer),
                    new dev.gimnasio.sistemagimnasio.application.usecase.users.CreateUser(users, HASHER, transactions,
                            authorizer),
                    new dev.gimnasio.sistemagimnasio.application.usecase.users.UpdateUser(users, HASHER, transactions,
                            authorizer),
                    new dev.gimnasio.sistemagimnasio.application.usecase.users.SetUserActive(users, transactions,
                            authorizer),
                    new dev.gimnasio.sistemagimnasio.application.usecase.users.DeleteUser(users, transactions,
                            authorizer));
        }
    }

    /** Tema que no se guarda en ningún lado. */
    public static Themes themes(Themes.Theme initial) {
        Themes themes = new Themes(new Themes.Store() {
            @Override
            public Optional<String> load() {
                return Optional.of(initial.name());
            }

            @Override
            public void save(String value) {
            }
        });
        return themes;
    }
}
