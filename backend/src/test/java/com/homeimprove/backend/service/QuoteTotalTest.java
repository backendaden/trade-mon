package com.homeimprove.backend.service;
import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
@org.junit.jupiter.api.Tag("contractor-bids")
@org.junit.jupiter.api.Tag("quote-comparison")
class QuoteTotalTest {
    @Test void materialBreakdownNeverIncreasesTheInclusiveQuotePrice() {
        var quotes=mock(QuoteRepository.class);var users=mock(UserRepository.class);
        var ratings=mock(RatingRepository.class);var projects=mock(ProjectRequestRepository.class);
        var estimates=mock(MaterialEstimateRepository.class);
        var service=new QuoteService(quotes,users,ratings,projects,estimates);
        var quote=new Quote();quote.setId(1L);quote.setContractorId(2L);quote.setCustomerId(3L);
        quote.setProjectRequestId(4L);quote.setPrice(new BigDecimal("100.00"));
        when(quotes.findById(1L)).thenReturn(Optional.of(quote));
        var estimate=new MaterialEstimate();estimate.setProjectRequestId(4L);
        estimate.setContractorId(2L);estimate.setTotalCost(new BigDecimal("30.00"));
        when(estimates.findFirstByProjectRequestIdAndContractorIdOrderByCreatedAtDescIdDesc(4L,2L)).thenReturn(Optional.of(estimate));
        var result=service.findById(1L).orElseThrow();
        assertEquals(new BigDecimal("100.00"),result.getPrice());
        assertEquals(new BigDecimal("30.00"),result.getMaterialEstimate().totalCost());
        when(estimates.findFirstByProjectRequestIdAndContractorIdOrderByCreatedAtDescIdDesc(4L,2L)).thenReturn(Optional.empty());
        result=service.findById(1L).orElseThrow();
        assertEquals(new BigDecimal("100.00"),result.getPrice());assertNull(result.getMaterialEstimate());
    }
}
