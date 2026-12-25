package com.team.capacity.exchange.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 行级校验失败明细。
 *
 * <p>{@code row} 用 <b>Excel 行号</b>（表头是 1，第一条数据是 2），不是「第几条数据」：
 * 用户是拿着 Excel 改数据的，报「第 12 行」他能直接点行号跳过去；
 * 报「第 11 条数据有问题」他还得自己加减一次，多一步就可能放弃重来。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ImportFailureVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Excel 行号，从 2 开始（第 1 行是表头） */
    private Integer row;

    /** 列名，取自 {@code ExchangeColumn#getHeader()} */
    private String column;

    /** 可直接展示的中文原因 */
    private String message;
}
