package br.com.marejoias.customer.stepdefs;

import br.com.marejoias.customer.controller.dto.CustomerUpdateDTO;
import br.com.marejoias.customer.domain.entity.Address;
import br.com.marejoias.customer.repository.AddressRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

@SpringBootTest
public class CustomerStepDefs {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AddressRepository addressRepository;

    private ResultActions resultActions;
    private UUID currentCustomerId;
    private final Map<String, UUID> addressIdsByEmail = new HashMap<>();


    @Dado("que existe um cliente com ID válido e nome {string}")
    public void que_existe_um_cliente_com_id_valido_e_nome(String nome) {

        User user = User.builder()
                .name(nome)
                .email("atualizacao@teste.com")
                .cpf("11122233344")
                .passwordHash("senha123")
                .role(Role.CUSTOMER)
                .build();

        user = userRepository.save(user);
        this.currentCustomerId = user.getId();
    }

    @Quando("eu enviar um pedido PUT para alterar o nome para {string}")
    public void eu_enviar_um_pedido_put_para_alterar_o_nome_para(String novoNome) throws Exception {
        CustomerUpdateDTO dto = new CustomerUpdateDTO(novoNome);

        resultActions = mockMvc.perform(put("/api/v1/customers/" + currentCustomerId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dto))
                .with(user("atualizacao@teste.com").roles("CUSTOMER")));
    }

    @Então("o sistema deve atualizar o cliente e retornar o status {int}")
    public void o_sistema_deve_atualizar_o_cliente_e_retornar_o_status(int statusEsperado) throws Exception {
        resultActions.andExpect(status().is(statusEsperado));
    }


    @Dado("que o cliente {string} já possui {int} endereços cadastrados")
    public void que_o_cliente_ja_possui_enderecos_cadastrados(String nomeCliente, Integer qtdeEnderecos) {
        User user = User.builder()
                .name(nomeCliente)
                .email("maria@teste.com")
                .cpf("99999999999")
                .passwordHash("senha123")
                .role(Role.CUSTOMER)
                .build();

        for (int i = 0; i < qtdeEnderecos; i++) {
            Address address = Address.builder()
                    .zipCode("00000-00" + i)
                    .street("Rua " + i)
                    .build();
            user.addAddress(address);
        }

        user = userRepository.save(user);
        this.currentCustomerId = user.getId();
    }

    @Quando("o sistema tentar adicionar um quarto endereço com CEP {string}")
    public void o_sistema_tentar_adicionar_um_quarto_endereco_com_cep(String cep) throws Exception {
        String jsonPayload = String.format("{\"zipCode\": \"%s\", \"street\": \"Rua Nova Teste\"}", cep);

        // Rota /me/addresses utilizando o e-mail maria@teste.com (simulado no 'user')
        resultActions = mockMvc.perform(post("/api/v1/customers/me/addresses")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonPayload)
                .with(user("maria@teste.com").roles("CUSTOMER")));
    }

    @Então("o sistema deve recusar a adição do endereço")
    public void o_sistema_deve_recusar_a_adicao_do_endereco() throws Exception {
        resultActions.andExpect(status().isUnprocessableEntity());
    }

    @Então("retornar uma mensagem de erro informando limite máximo de endereços")
    public void retornar_uma_mensagem_de_erro_informando_limite_maximo_de_enderecos() throws Exception {
        resultActions.andExpect(jsonPath("$.message").value("Limite máximo de endereços atingido"));
    }

    @Dado("que o cliente {string} com e-mail {string} possui o endereço {string} na rua {string}")
    public void que_o_cliente_com_email_possui_o_endereco(String nome, String email, String cep, String rua) {
        User user = User.builder()
                .name(nome)
                .email(email)
                .cpf(cpfFor(email))
                .passwordHash("senha123")
                .role(Role.CUSTOMER)
                .build();

        user.addAddress(Address.builder()
                .zipCode(cep)
                .street(rua)
                .build());

        User savedUser = userRepository.save(user);
        Address savedAddress = savedUser.getAddresses().get(savedUser.getAddresses().size() - 1);
        addressIdsByEmail.put(email, savedAddress.getId());
    }

    @Quando("eu listar os meus endereços autenticado como {string}")
    public void eu_listar_os_meus_enderecos_autenticado_como(String email) throws Exception {
        resultActions = mockMvc.perform(get("/api/v1/customers/me/addresses")
                .with(user(email).roles("CUSTOMER")));
    }

    @Então("a API de clientes deve retornar o status {int}")
    public void a_api_de_clientes_deve_retornar_o_status(int statusEsperado) throws Exception {
        resultActions.andExpect(status().is(statusEsperado));
    }

    @Então("a lista deve conter apenas o endereço {string} com CEP {string}")
    public void a_lista_deve_conter_apenas_o_endereco_com_cep(String rua, String cep) throws Exception {
        resultActions.andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").exists())
                .andExpect(jsonPath("$[0].street").value(rua))
                .andExpect(jsonPath("$[0].zipCode").value(cep));
    }

    @Quando("eu remover o meu endereço autenticado como {string}")
    public void eu_remover_o_meu_endereco_autenticado_como(String email) throws Exception {
        UUID addressId = addressIdsByEmail.get(email);
        resultActions = mockMvc.perform(delete("/api/v1/customers/me/addresses/" + addressId)
                .with(user(email).roles("CUSTOMER")));
    }

    @Quando("eu tentar remover o endereço do cliente {string} autenticado como {string}")
    public void eu_tentar_remover_o_endereco_do_cliente_autenticado_como(String emailDono,
                                                                         String emailAutenticado) throws Exception {
        UUID addressId = addressIdsByEmail.get(emailDono);
        resultActions = mockMvc.perform(delete("/api/v1/customers/me/addresses/" + addressId)
                .with(user(emailAutenticado).roles("CUSTOMER")));
    }

    @Então("o endereço do cliente {string} deve ser removido da base de dados")
    public void o_endereco_do_cliente_deve_ser_removido_da_base_de_dados(String email) {
        assertTrue(addressRepository.findById(addressIdsByEmail.get(email)).isEmpty(),
                "O endereço do cliente " + email + " deveria ter sido removido");
    }

    @Então("o endereço do cliente {string} não deve ser removido da base de dados")
    public void o_endereco_do_cliente_nao_deve_ser_removido_da_base_de_dados(String email) {
        assertTrue(addressRepository.findById(addressIdsByEmail.get(email)).isPresent(),
                "O endereço do cliente " + email + " não deveria ter sido removido");
    }

    /**
     * Gera um CPF numérico de 11 dígitos determinístico por e-mail, apenas para
     * satisfazer a unicidade do seed de testes sem depender de valores fixos.
     */
    private String cpfFor(String email) {
        return String.format("%011d", Math.abs((long) email.hashCode()) % 100_000_000_000L);
    }
}
